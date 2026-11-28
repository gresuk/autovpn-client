# AutoVPN Client

Lightweight Android VPN client for head units, using Xray-core through the official [XTLS/libXray](https://github.com/XTLS/libXray) Android binding.

> **Status: early development.** The Android project and VLESS parser/config generator are in place. The native Xray runtime, Android TUN service and actual reconnection logic are not integrated yet. CI builds are in progress; no APK release is published.

## Current implementation

- Android application scaffold (Kotlin, Jetpack Compose, minSdk 26 / Android 8.0).
- VLESS URI parser for UUID, host, port, encryption, flow, TCP transport and REALITY fields.
- Percent-decoding for `sni`, `spx`, fragment and other query values; literal plus signs are preserved.
- Unknown query parameters are retained instead of silently discarded.
- Minimal Xray JSON generator for **VLESS + TCP + REALITY + XTLS Vision**.
- Unit tests for parsing and generated outbound configuration.
- Separate launcher icon/entry named **Перезапуск VPN**. It is currently an explicit placeholder; it does not yet restart a live tunnel.

## Target connection format

The first acceptance target is VLESS + TCP + REALITY + Vision, including `encryption`, `flow`, `fp`, `pbk`, `sid`, `sni`, `spx`, and optional extension parameters such as `support-x25519mlkem768`.

The sample URI from development discussion is **not stored in this repository**. Never commit real UUIDs, subscription URLs or private keys.

## Planned protocol support

| Protocol | Planned scope |
|---|---|
| VLESS | REALITY, TLS, Vision; TCP first |
| VMess | Common transports and TLS |
| Trojan | TLS |
| Shadowsocks | SIP002 links / common methods |
| SOCKS | Optional profile support |

The parser and config generator will be extended protocol-by-protocol with tests. Unsupported options must be reported, not silently ignored.

## Restart shortcut

A second launcher entry named **Перезапуск VPN** is included so it can be placed directly on a head-unit home screen without opening the main app.

Target behavior:
1. Inspect the actual VPN/core state.
2. Leave a healthy tunnel untouched.
3. Restart only a failed or unresponsive tunnel.
4. Use bounded retries/backoff and record diagnostics.
5. Report the result without opening the full interface.

**Current limitation:** the launcher entry is a placeholder until the shared VPN controller and libXray runtime are wired in.

## Architecture

- `profile/`: share-link parsing and Xray JSON generation.
- `vpn/`: planned Android `VpnService`, TUN lifecycle and core controller.
- `watchdog/`: planned health checks, wake/network recovery and retry policy.
- `trigger/`: separate launcher entry for quick restart.
- `docs/ARCHITECTURE.md`: detailed design and milestones.

## Build

Requirements: JDK 17, Android SDK 35, Gradle 8.13.

```bash
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

GitHub Actions runs the same debug build and unit tests on pushes and pull requests. The workflow artifact is a development APK, not a signed production release.

## Xray engine

The planned engine integration is the official [XTLS/libXray](https://github.com/XTLS/libXray), which wraps Xray-core and provides an Android gomobile build. Its API is versioned and can change; we will pin a specific release and adapt it behind our own Kotlin interface. See the upstream [API and Android build notes](https://github.com/XTLS/libXray).

## Roadmap

1. [x] Android Gradle project scaffold.
2. [x] VLESS URI parser and unit tests.
3. [x] VLESS REALITY TCP Vision Xray JSON generator and tests.
4. [x] Separate launcher entry for **Перезапуск VPN** (placeholder).
5. [ ] Pin libXray and integrate its Android AAR.
6. [ ] Implement Android `VpnService` and TUN file descriptor handling.
7. [ ] Connect / disconnect and VPN permission flow.
8. [ ] Make the quick-restart entry invoke the shared controller.
9. [ ] Add traffic-through-tunnel health checks and watchdog recovery.
10. [ ] Add subscriptions, then VMess / Trojan / Shadowsocks.
11. [ ] Test deep sleep, wake and long-running operation on DUDU4.

## Licensing

This project is not affiliated with or endorsed by XTLS, Xray or HAPP. Review upstream licenses and notices before distributing builds that include libXray/Xray-core.
