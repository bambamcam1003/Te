package com.rawnet.viewer.vpn.relay

import java.nio.channels.DatagramChannel

class UdpSession(
    val key: SessionKey,
    val channel: DatagramChannel,
    val clientAddress: ByteArray,
    val clientPort: Int,
    val remoteAddress: ByteArray,
    val remotePort: Int
) {
    @Volatile var lastActivity: Long = System.currentTimeMillis()
}
