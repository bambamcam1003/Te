package com.rawnet.viewer.vpn.relay

import java.nio.channels.SocketChannel

enum class TcpState {
    CONNECTING,
    SYN_ACK_SENT,
    ESTABLISHED,
    CLOSING,
    CLOSED
}

/**
 * One relayed TCP connection. This device is the "server" from the client
 * (device kernel)'s point of view: it terminates the client's TCP connection
 * itself and proxies the payload over a second, real socket to the actual
 * destination. Sequence numbers below are unsigned 32-bit values widened to
 * Long for ordinary arithmetic.
 */
class TcpSession(
    val key: SessionKey,
    val channel: SocketChannel,
    val clientAddress: ByteArray,
    val clientPort: Int,
    val remoteAddress: ByteArray,
    val remotePort: Int
) {
    var state: TcpState = TcpState.CONNECTING

    var clientIsn: Long = 0
    /** Next sequence number we expect from the client == the ack value we send it. */
    var clientNext: Long = 0

    var ourIsn: Long = 0
    /** Next sequence number we will use when sending to the client. */
    var ourNext: Long = 0

    /** Most recently advertised client receive window, used to throttle remote->client reads. */
    @Volatile var clientWindow: Int = 65535

    var finReceivedFromClient = false
    var finSentToClient = false
    var remoteClosed = false

    @Volatile var lastActivity: Long = System.currentTimeMillis()

    fun touch() {
        lastActivity = System.currentTimeMillis()
    }
}
