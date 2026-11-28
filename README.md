# AutoVPN Client

A lightweight Android VPN client for Android head units, built around Xray-core with a reliability-first watchdog.

> **Project status:** early development / architecture scaffold. No installable APK is available yet.

## Goals

- Android 8.0 (API 26)+, with Android head units such as DUDU4 as the primary target.
- VLESS + TCP + REALITY + XTLS Vision as the first-class profile.
- Import single share links and subscription URLs.
- Keep the interface compact and function-focused.
- Run a native Android `VpnService` with Xray-core.
- Recover safely after deep sleep, network changes, core crashes, or a dead tunnel.
- Provide a separate launcher action: **Перезапуск VPN** (Restart VPN), usable without opening the main UI.

## Planned protocol support

| Protocol | Initial scope |
|---|---|
| VLESS | REALITY, TLS, Vision; TCP first |
| VMess | Common supported transports and TLS |
| Trojan | TLS |
| Shadowsocks | Common SIP002 links / methods |
| SOCKS | Optional outbound/profile support |

Actual support depends on the selected Xray-core version and validated configuration conversion. Unsupported link parameters must be preserved or reported, never silently discarded.

## Quick restart action

The companion launcher entry **Перезапуск VPN** is a core requirement, not a cosmetic shortcut.

Expected behavior:
1. Receive an explicit restart request.
2. Ask the VPN controller to inspect the current tunnel/core state.
3. If the tunnel is healthy, do not toggle it.
4. If it is unhealthy, perform a bounded recovery sequence.
5. Report the result through a notification/diagnostic event.

The action must not blindly toggle a working VPN. Android's VPN consent flow and background execution restrictions must be respected.

## Reliability design

- Separate profile parsing, Xray configuration generation, core lifecycle, Android VPN plumbing, and watchdog policy.
- Use explicit connection states instead of inferring connectivity from a single Android flag.
- Distinguish an active Android VPN interface from working internet traffic through the tunnel.
- Use a bounded health check with timeout and backoff.
- Avoid reconnect loops and duplicate restart requests.
- Persist the selected profile and diagnostic state.
- Reconcile state after boot, screen wake, Wi-Fi/mobile network changes, and process recreation.
- Keep a bounded event log for diagnosis.

## Security

- Do not commit real UUIDs, subscription URLs, private keys, or user configuration files.
- Treat subscription URLs as credentials.
- Redact secrets from logs and crash reports.
- Store sensitive profile data using Android Keystore-backed encryption where practical.
- Never embed the sample credentials from chat or screenshots in this repository.

## Planned structure

```
app/                 Android application, UI, profile management
core/                Xray integration and configuration conversion
vpn/                 Android VpnService and tunnel lifecycle
watchdog/            Health checks, recovery policy, wake/network events
trigger/              Launcher-visible "Перезапуск VPN" entry point
docs/                 Architecture, compatibility, testing notes
```

The exact Gradle module boundaries may change as the implementation is built and tested.

## Development principles

1. Build a minimal end-to-end VLESS REALITY Vision connection first.
2. Validate generated Xray JSON against the pinned core version.
3. Add a real tunnel health probe before implementing automatic recovery.
4. Implement the restart shortcut on top of the same controller used by the main app.
5. Test deep-sleep/wake behavior on the target head unit, not only an emulator.

## License

License has not been selected yet. Do not assume this project is affiliated with or endorsed by XTLS, Xray, or HAPP.
