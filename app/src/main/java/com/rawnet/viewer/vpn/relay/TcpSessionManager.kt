package com.rawnet.viewer.vpn.relay

import android.net.VpnService
import com.rawnet.viewer.vpn.TunWriter
import com.rawnet.viewer.vpn.net.IpUtils
import com.rawnet.viewer.vpn.net.Ipv4Header
import com.rawnet.viewer.vpn.net.TcpHeader
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.CancelledKeyException
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.nio.channels.SocketChannel
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Terminates each client (device) TCP connection locally and proxies its payload over a real
 * socket to the actual destination — the standard "tun2socks"-style NAT a non-root VpnService
 * needs to keep normal internet access working while every packet is also captured.
 *
 * This is a deliberately simplified TCP state machine: it assumes in-order delivery from the
 * local kernel (true in practice for locally-originated traffic routed through a TUN device),
 * has no retransmission timers, and approximates flow control from the client's last-advertised
 * window rather than tracking unacked bytes precisely. That's sufficient for a diagnostic
 * capture tool; it is not a spec-complete TCP/IP stack.
 */
class TcpSessionManager(
    private val vpnService: VpnService,
    private val selector: Selector,
    private val tunWriter: TunWriter,
    private val onInboundPacket: (ByteArray, Int) -> Unit
) {
    private val sessions = ConcurrentHashMap<SessionKey, TcpSession>()
    private val readBuffer = ByteBuffer.allocate(65535)

    fun handleOutbound(ip: Ipv4Header, tcp: TcpHeader, payload: ByteArray, payloadOffset: Int, payloadLength: Int) {
        val key = SessionKey(
            Ipv4Header.PROTO_TCP, tcp.sourcePort,
            IpUtils.toDottedString(ip.destinationAddress), tcp.destinationPort
        )

        if (tcp.isRst) {
            sessions.remove(key)?.let { closeQuietly(it.channel) }
            return
        }

        var session = sessions[key]
        if (session == null) {
            if (!tcp.isSyn) return
            val channel = try {
                SocketChannel.open()
            } catch (e: IOException) {
                return
            }
            try {
                channel.configureBlocking(false)
                vpnService.protect(channel.socket())
            } catch (e: IOException) {
                closeQuietly(channel)
                return
            }
            val newSession = TcpSession(
                key, channel,
                ip.sourceAddress.copyOf(), tcp.sourcePort,
                ip.destinationAddress.copyOf(), tcp.destinationPort
            )
            newSession.clientIsn = tcp.sequenceNumber
            newSession.clientNext = tcp.sequenceNumber + 1
            newSession.ourIsn = Random.nextInt().toLong() and 0xFFFFFFFFL
            newSession.ourNext = newSession.ourIsn
            newSession.clientWindow = tcp.window
            sessions[key] = newSession
            try {
                channel.connect(InetSocketAddress(InetAddress.getByAddress(ip.destinationAddress), tcp.destinationPort))
                channel.register(selector, SelectionKey.OP_CONNECT, newSession)
            } catch (e: IOException) {
                sessions.remove(key)
                closeQuietly(channel)
                return
            }
            selector.wakeup()
            return
        }

        session.touch()
        session.clientWindow = tcp.window

        if (session.state == TcpState.ESTABLISHED || session.state == TcpState.SYN_ACK_SENT) {
            if (tcp.sequenceNumber == session.clientNext) {
                if (payloadLength > 0 && session.state == TcpState.ESTABLISHED) {
                    try {
                        session.channel.write(ByteBuffer.wrap(payload, payloadOffset, payloadLength))
                        session.clientNext += payloadLength
                    } catch (e: IOException) {
                        abort(session)
                        return
                    }
                }
                if (tcp.isFin && !session.finReceivedFromClient) {
                    session.finReceivedFromClient = true
                    session.clientNext += 1
                    try {
                        session.channel.shutdownOutput()
                    } catch (_: IOException) {
                    }
                }
                if (payloadLength > 0 || tcp.isFin) sendAck(session)
            } else if (payloadLength > 0 || tcp.isFin) {
                sendAck(session)
            }

            if (session.state == TcpState.SYN_ACK_SENT && tcp.isAck) {
                session.state = TcpState.ESTABLISHED
            }
        }

        if (session.finReceivedFromClient && session.remoteClosed) {
            finishClose(session)
        }
    }

    fun handleConnectable(selectionKey: SelectionKey) {
        val session = selectionKey.attachment() as? TcpSession ?: return
        val connected = try {
            session.channel.finishConnect()
        } catch (e: IOException) {
            false
        }
        if (!connected) {
            abort(session)
            return
        }
        session.state = TcpState.SYN_ACK_SENT
        session.ourNext = session.ourIsn + 1
        sendSynAck(session)
        try {
            selectionKey.interestOps(SelectionKey.OP_READ)
        } catch (_: CancelledKeyException) {
        }
    }

    fun handleReadable(selectionKey: SelectionKey) {
        val session = selectionKey.attachment() as? TcpSession ?: return
        if (session.state != TcpState.ESTABLISHED) return
        if (session.clientWindow <= 0) {
            try {
                selectionKey.interestOps(0)
            } catch (_: CancelledKeyException) {
            }
            return
        }

        readBuffer.clear()
        readBuffer.limit(minOf(readBuffer.capacity(), session.clientWindow))
        val n = try {
            session.channel.read(readBuffer)
        } catch (e: IOException) {
            -1
        }

        if (n < 0) {
            session.remoteClosed = true
            sendFinIfNeeded(session)
            if (session.finReceivedFromClient) finishClose(session)
            try {
                selectionKey.interestOps(0)
            } catch (_: CancelledKeyException) {
            }
            return
        }
        if (n == 0) return

        session.touch()
        readBuffer.flip()
        val payload = ByteArray(readBuffer.remaining())
        readBuffer.get(payload)
        sendData(session, payload)
        session.clientWindow = maxOf(0, session.clientWindow - n)
    }

    fun sweepIdle(timeoutMs: Long) {
        val now = System.currentTimeMillis()
        val iterator = sessions.entries.iterator()
        while (iterator.hasNext()) {
            val session = iterator.next().value
            if (now - session.lastActivity > timeoutMs) {
                iterator.remove()
                closeQuietly(session.channel)
            }
        }
    }

    fun closeAll() {
        sessions.values.forEach { closeQuietly(it.channel) }
        sessions.clear()
    }

    private fun abort(session: TcpSession) {
        sendRst(session)
        sessions.remove(session.key)
        closeQuietly(session.channel)
    }

    private fun finishClose(session: TcpSession) {
        sendFinIfNeeded(session)
        session.state = TcpState.CLOSED
        sessions.remove(session.key)
        closeQuietly(session.channel)
    }

    private fun sendFinIfNeeded(session: TcpSession) {
        if (session.finSentToClient) return
        session.finSentToClient = true
        sendSegment(session, TcpHeader.FIN or TcpHeader.ACK, ByteArray(0))
        session.ourNext += 1
    }

    private fun sendSynAck(session: TcpSession) {
        sendSegment(session, TcpHeader.SYN or TcpHeader.ACK, ByteArray(0), seqOverride = session.ourIsn)
    }

    private fun sendAck(session: TcpSession) {
        sendSegment(session, TcpHeader.ACK, ByteArray(0))
    }

    private fun sendRst(session: TcpSession) {
        sendSegment(session, TcpHeader.RST or TcpHeader.ACK, ByteArray(0))
    }

    private fun sendData(session: TcpSession, payload: ByteArray) {
        sendSegment(session, TcpHeader.PSH or TcpHeader.ACK, payload)
        session.ourNext += payload.size
    }

    private fun sendSegment(session: TcpSession, flags: Int, payload: ByteArray, seqOverride: Long? = null) {
        val packet = ByteArray(Ipv4Header.MIN_HEADER_LENGTH + TcpHeader.MIN_HEADER_LENGTH + payload.size)
        val length = TcpHeader.buildSegment(
            packet, 0,
            session.remoteAddress, session.clientAddress,
            session.remotePort, session.clientPort,
            seqOverride ?: session.ourNext, session.clientNext,
            flags, OUR_WINDOW,
            payload, 0, payload.size,
            ttl = 64, identification = tunWriter.nextIdentification()
        )
        tunWriter.write(packet, length)
        onInboundPacket(packet, length)
    }

    private fun closeQuietly(channel: SocketChannel) {
        try {
            channel.close()
        } catch (_: IOException) {
        }
    }

    companion object {
        private const val OUR_WINDOW = 65535
    }
}
