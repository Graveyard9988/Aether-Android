# Third-party components

- **Aether core** v2.5.0 — https://github.com/CluvexStudio/Aether — AGPL-3.0.
  The official `aether-android-arm64` release binary is packaged unmodified
  (checksum-verified in CI) and executed as a separate process.
- **psiphon-tunnel-core** — bundled in the Aether release tarball's `pt/`
  folder — GPL-3.0. Packaged unmodified (checksum-verified in CI) as
  `libpsiphon.so`; the core runs it for `--handshake-via <region>`.
- **lyrebird** (Tor pluggable transport) — bundled in the same `pt/` folder —
  BSD-style Tor Project license / GPL-3.0 parts. Packaged unmodified
  (checksum-verified in CI) as `liblyrebird.so` for Tor bridge modes.
  Upstream license notices ship inside the APK under `assets/licenses/`.
- **hev-socks5-tunnel** 2.21.0 — https://github.com/heiher/hev-socks5-tunnel —
  MIT License. The official `.aar` is used unmodified (checksum-verified in CI)
  as the TUN-to-SOCKS5 bridge.
