# AutoVPN Client

Native Android VPN client for head units, using the official [XTLS/libXray](https://github.com/XTLS/libXray) Android runtime.

> **Status: experimental 0.3.0.** The app now includes network-loss/recovery handling and an Android emulator UI smoke test. It still requires real-device testing; a successful build does not prove that a VLESS tunnel connects or routes traffic correctly.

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
- Service uses `START_STICKY` and monitors default network availability; after a network is lost and restored it schedules a tunnel restart.
- Unit tests cover VLESS parsing and the generated TUN/VLESS configuration.
- GitHub Actions downloads the pinned upstream AAR, builds the APK, runs unit tests and Android lint, and runs a basic UI smoke test on an Android emulator.

## First supported profile

The initial connection target is:

- VLESS
- TCP transport
- REALITY security
- `xtls-rprx-vision` flow
- Chrome fingerprint (if omitted)
- `pbk`, `sid`, `sni`, optional `spx`

The app currently rejects unsupported transports and flows rather than silently trying to run them.

## Restart and recovery

The launcher entry **Перезапуск VPN** is designed for head units where widgets are unavailable.

- If Android VPN permission has not been granted, the main app opens to request it.
- Otherwise it sends a restart action to the VPN service.
- The service stops its current managed Xray instance and starts it again from the encrypted saved profile.
- Network callback recovery restarts the tunnel after the default network is lost and becomes available again.

This is not yet a traffic-level health check. It does not currently detect every possible Xray core hang or prove internet reachability through the tunnel.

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
gradle :app:lintDebug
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
5. Add watchdog recovery after deep sleep and Xray core failure.
6. Test long-running operation and wake recovery on the target DUDU4 head unit.
7. Add subscription import, then VMess, Trojan and Shadowsocks.

## License

The project license has not yet been selected. Review the upstream libXray/Xray-core licenses and notices before distributing builds that bundle the engine.
