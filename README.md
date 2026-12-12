# Aether-Android

Android VPN client for the [Aether](https://github.com/CluvexStudio/Aether) core
(v2.5.0), a Rust userspace WARP/MASQUE tunnelling core for censored networks.

The app runs the official Aether `android-arm64` binary (downloaded in CI from
upstream releases and checksum-verified), exposes its local SOCKS5 proxy
(`127.0.0.1:1819`), and captures all device traffic through an Android
`VpnService` TUN bridged to that proxy with
[hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel) (MIT).

## Features

- Modes: MASQUE HTTP/3, MASQUE HTTP/2, WireGuard, gool (WireGuard over
  MASQUE), gool-classic (nested WireGuard), mim (MASQUE in MASQUE)
- Foreign exit IP on HTTP/3 via `--handshake-via` (country code such as `DE`,
  or your own proxy URL): the handshake goes through a helper abroad, then the
  QUIC connection migrates to your own line and the exit stays abroad
- gool exit-country selection via `--nat64` (Auto / NL / GB / FI / US / off)
- MASQUE SNI list (`--masque-sni`), endpoint scan profile, obfuscation
  (`--noize`) profile
- Live core log view, persistent identity (`--config` in app storage)

## Use

1. Install the arm64 APK from Releases.
2. On HyperOS/MIUI, enable **Autostart** for the app and set battery usage to
   **unrestricted** — otherwise Android may refuse to start the VPN service.
3. Pick a mode (default: MASQUE HTTP/3 with handshake-via `DE`), tap **Start**,
   grant the VPN permission.
4. Verify the exit IP/country (e.g. https://www.cloudflare.com/cdn-cgi/trace
   should show `warp=on` and the chosen exit country).
5. Tap **Stop** to disconnect.

## Build

GitHub Actions (`.github/workflows/build.yml`) builds the APK: it downloads the
pinned Aether v2.5.0 android-arm64 tarball and hev-socks5-tunnel 2.21.0 AAR,
verifies their SHA-256 checksums, signs with a stable debug key (so updates
install in place), and verifies the APK certificate. The tarball's `pt/`
runtime helpers (psiphon-tunnel-core for `--handshake-via`, lyrebird for Tor
bridges) are packaged alongside the core and wired up via
`AETHER_PSIPHON_BIN` / `AETHER_TOR_PT`.

## Licence

AGPL-3.0, same as Aether. See `LICENSE`. The Aether core is by
[CluvexStudio](https://github.com/CluvexStudio/Aether); this app is an
independent client shell around the official binary. hev-socks5-tunnel is MIT
licensed (see `THIRD_PARTY.md`).
