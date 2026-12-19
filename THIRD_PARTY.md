# Third-party components

- **Aether core** TGIR0 52e295c — https://github.com/TGIR0/Aether — AGPL-3.0.
  Built from pinned source and executed as a separate process.
- **psiphon-tunnel-core** — GPL-3.0. Built with psiphon-build.sh as libpsiphon.so.
- **lyrebird** — BSD-style Tor Project license / GPL-3.0 parts.
  Built with pt-build.sh as liblyrebird.so.
  Upstream license notices ship inside the APK under `assets/licenses/`.
- **hev-socks5-tunnel** 2.21.0 — https://github.com/heiher/hev-socks5-tunnel —
  MIT License. The official `.aar` is used unmodified (checksum-verified in CI)
  as the TUN-to-SOCKS5 bridge.
