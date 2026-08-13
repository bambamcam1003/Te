package com.rawnet.viewer.vpn.relay

/**
 * Identifies a relay session. The tunnel only ever has one client (the device
 * itself, at a fixed virtual address), so client port + remote endpoint is
 * enough to disambiguate flows without tracking the client address too.
 */
data class SessionKey(
    val protocol: Int,
    val clientPort: Int,
    val remoteAddress: String,
    val remotePort: Int
)
