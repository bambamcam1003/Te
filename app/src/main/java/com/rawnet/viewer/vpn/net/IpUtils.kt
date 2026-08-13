package com.rawnet.viewer.vpn.net

object IpUtils {
    fun toDottedString(address: ByteArray): String =
        "${address[0].toInt() and 0xFF}.${address[1].toInt() and 0xFF}." +
            "${address[2].toInt() and 0xFF}.${address[3].toInt() and 0xFF}"

    fun protocolName(protocol: Int): String = when (protocol) {
        Ipv4Header.PROTO_TCP -> "TCP"
        Ipv4Header.PROTO_UDP -> "UDP"
        Ipv4Header.PROTO_ICMP -> "ICMP"
        else -> "0x${protocol.toString(16)}"
    }
}
