# Raw Net Viewer

An Android app for viewing this device's raw network traffic — no root required.

It uses `VpnService` to capture every IPv4 packet the device sends and receives, relays UDP/TCP
flows to their real destinations (so normal connectivity keeps working while capturing), and lets
you browse captured packets with a hex/ASCII dump of the raw bytes. Captures can be exported as a
standard `.pcap` file for inspection in Wireshark.

## How it works

- `vpn/CaptureVpnService.kt` establishes a local TUN interface via `VpnService.Builder` and routes
  all device traffic (`0.0.0.0/0`) through it.
- One thread reads raw packets off the TUN device; another thread runs a `java.nio.Selector` event
  loop over the relay sockets.
- `vpn/relay/UdpSessionManager.kt` and `vpn/relay/TcpSessionManager.kt` NAT each flow to a real
  `DatagramChannel`/`SocketChannel`, protected via `VpnService.protect()` so relay traffic doesn't
  loop back into the tunnel, and translate responses back into IPv4 packets written to the TUN
  device.
- Every packet (both directions) is parsed (`vpn/net/`) and logged to a Room database
  (`data/`), capped at a rolling 5,000-packet window.
- `ui/` is a small Jetpack Compose UI: a live packet list with filtering, a detail screen with a
  hex dump, and PCAP export via the system "Save As" picker.

**Known limitation:** the TCP relay (`TcpSessionManager`) is a deliberately simplified state
machine — it assumes in-order delivery from the local kernel (true in practice for this use case),
has no retransmission timer, and approximates flow control from the client's last-advertised
window. It's built for a diagnostic capture tool, not as a spec-complete TCP/IP stack.

## Building

Requires JDK 17+ and the Android SDK (compileSdk/targetSdk 34, minSdk 26).

```
./gradlew assembleDebug   # build the APK
./gradlew testDebugUnitTest   # run unit tests (packet parsing, checksums, pcap writer)
```

Install with `adb install app/build/outputs/apk/debug/app-debug.apk`, or open the project in
Android Studio and run it.

## Using the app

1. Tap **Start**. Android will show the standard "connection request" dialog for a local VPN —
   approve it. Traffic never leaves the device; the tunnel is purely local.
2. Browse other apps, or just do anything on the device — captured packets appear live in the
   list.
3. Tap a packet to see its parsed headers and full hex dump.
4. Use the filter field to narrow by IP, port, or protocol.
5. Tap the share icon to export the current capture as a `.pcap` file (openable in Wireshark).
