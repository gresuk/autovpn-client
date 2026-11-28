# AutoVPN Client

Native Android VPN client for head units, using the official [XTLS/libXray](https://github.com/XTLS/libXray) Android runtime.

> **Status: experimental 0.2.0.** The app now contains a VLESS REALITY profile parser, Xray config generation, Android `VpnService` plumbing, encrypted profile storage and a one-tap restart entry. Runtime behavior still needs device testing on DUDU4; this is not yet a production release.

## Implemented

- Kotlin + Jetpack Compose Android app (Android 8.0+, API 26).
- Official libXray Android AAR pinned to `v26.11.9`, downloaded by CI from the upstream release.
- VLESS URI parsing: UUID, host, port, encryption, flow, TCP, REALITY, fingerprint, public key, short ID, SNI and SpiderX.
- Unknown query parameters are retained by the parser.
- Xray JSON generation for VLESS + TCP + REALITY + XTLS Vision.
- Android `VpnService` creates a TUN interface and passes its file descriptor through the libXray config environment.
- libXray bridge uses the versioned Invoke API and registers Android socket protection callbacks.
- Saved VLESS share links are encrypted with AES-GCM using an Android Keystore key.
- Separate launcher entry **Перезапуск VPN** requests a guarded restart through the same VPN service.
- Unit tests cover VLESS parsing and the generated TUN/VLESS configuration.
- GitHub Actions downloads the pinned upstream AAR, builds the APK and runs unit tests.

## First supported profile

The initial connection target is:

- VLESS
- TCP transport
- REALITY security
- `xtls-rprx-vision` flow
- Chrome fingerprint (if omitted)
- `pbk`, `sid`, `sni`, optional `spx`

The app currently rejects unsupported transports and flows rather than silently trying to run them.

## Restart shortcut

The launcher entry **Перезапуск VPN** is designed for head units where widgets are unavailable.

- If Android VPN permission has not been granted, the main app opens to request it.
- Otherwise it sends a restart action to the VPN service.
- The service stops its current managed Xray instance and starts it again from the encrypted saved profile.

This first implementation is a direct restart action. It does not yet perform a traffic-level health check or decide whether an existing tunnel is healthy.

## Security

- Profile share links are stored encrypted using AES-GCM and Android Keystore.
- Real UUIDs, subscription links and keys must never be committed to Git.
- Logs and notifications should not expose the UUID or public/private profile material.
- The app is not affiliated with XTLS, Xray or HAPP.

## Build

Requirements: JDK 17, Android SDK Platform 36, Gradle 8.13.

```bash
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

The CI workflow downloads the upstream artifact:

- libXray release: [v26.11.9](https://github.com/XTLS/libXray/releases/tag/v26.11.9)
- Android archive: `libxray-android.zip`
- AAR extracted into `app/libs/libXray.aar` during CI (not committed to this repository).

## Current limitations / next milestones

1. Validate the gomobile API bridge against the pinned AAR on a real Android device.
2. Confirm the Xray TUN inbound and IPv4/IPv6 routing behavior on Android.
3. Test a real VLESS REALITY Vision profile and verify traffic through the tunnel.
4. Add connection state reporting and a bounded connectivity probe.
5. Add watchdog recovery after deep sleep, Wi-Fi/mobile changes and core failure.
6. Add subscription import, then VMess, Trojan and Shadowsocks.
7. Test long-running operation and wake recovery on the target DUDU4 head unit.

## License

The project license has not yet been selected. Review the upstream libXray/Xray-core licenses and notices before distributing builds that bundle the engine.
