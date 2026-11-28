# Architecture and implementation plan

## 1. Target

Android 8.0+ head units (primary test target: DUDU4). The app prioritizes background reliability and clear diagnostics over visual design.

## 2. Components

- **Profile domain:** typed protocol models; import/export; parsing and validation.
- **Link parser:** VLESS, VMess, Trojan, Shadowsocks. Round-trip tests should cover every supported query parameter.
- **Config builder:** deterministic conversion from a profile to the pinned Xray-core JSON schema.
- **Xray runtime:** start/stop/restart core, capture structured errors, expose lifecycle state.
- **Android VPN layer:** foreground service based on `VpnService`; TUN file descriptor ownership and protection of the core's own sockets must be handled correctly.
- **Watchdog:** independent policy engine; health probe, backoff, debounce, recovery budget.
- **Wake/network observers:** boot, user-present/screen wake where available, connectivity changes.
- **Quick restart entry point:** separate launcher activity named **Перезапуск VPN**, delegating to the shared controller.
- **Diagnostics:** bounded event ring buffer, timestamps, state transitions, last health probe, recovery attempts and failure reason.

## 3. Connection state model

Suggested states:

`STOPPED -> STARTING -> CONNECTED -> DEGRADED -> RECOVERING -> CONNECTED`

Any state may transition to `ERROR` or `STOPPED`. A CONNECTED state requires both a live core process and a successful traffic-through-tunnel probe; Android's VPN indicator alone is insufficient.

## 4. Health checks and recovery

- Probe through the VPN path with a short timeout.
- Use at least one endpoint controlled/configured independently of the target proxy server where feasible.
- Treat DNS failure, route failure, and core process death as distinguishable conditions.
- Debounce transient network transitions.
- Use capped exponential backoff and a maximum retry budget.
- Never restart a healthy tunnel merely because the user tapped the quick action.
- Record each decision and result without secrets.

## 5. VLESS REALITY first

Initial acceptance case: a VLESS URI with TCP, REALITY, `flow=xtls-rprx-vision`, `fp`, `pbk`, `sid`, `sni`, `spx`, and optional future parameters.

Parser requirements:
- Parse percent-encoded values correctly.
- Preserve fragment/name.
- Validate required fields and provide actionable errors.
- Preserve supported optional parameters such as `support-x25519mlkem768`.
- Do not log the full URI.
- Unknown parameters must be retained in source metadata or surfaced as unsupported; do not silently discard them.

## 6. Android constraints

- Android permits only one active VPN service per user/profile.
- VPN user consent must be obtained through the platform API.
- Foreground service types, notification behavior, boot restrictions, and background-start rules must match the target SDK and Android release.
- Vendor firmware may suppress wake broadcasts or stop background work; test and document DUDU4-specific behavior.
- Do not claim instant recovery when the OS does not deliver an event or has suspended execution.

## 7. Delivery milestones

1. Repository scaffold and build configuration.
2. Link parser + tests (VLESS first).
3. Xray-core pinning and reproducible build.
4. VpnService integration and manual connect/disconnect.
5. Separate **Перезапуск VPN** launcher activity.
6. Health check and watchdog policy.
7. Subscription import/update.
8. VMess, Trojan, Shadowsocks.
9. DUDU4 deep-sleep soak testing and release pipeline.
