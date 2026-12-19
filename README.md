# Aether-Android

Android VPN client for the [Aether](https://github.com/TGIR0/Aether) core
(TGIR0 52e295c), a Rust userspace WARP/MASQUE tunnelling core for censored networks.

The app runs the TGIR0 arm64 executable built from pinned source in CI, exposes its local SOCKS5 proxy
(`127.0.0.1:1819`), and captures all device traffic through an Android
`VpnService` TUN bridged to that proxy with
[hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel) (MIT).

## Features

- Modes: MASQUE HTTP/3, MASQUE HTTP/2, WireGuard, gool (WireGuard over
  MASQUE), gool-classic (nested WireGuard), mim (MASQUE in MASQUE)
- Foreign exit IP on HTTP/3 via `--handshake-via` (country code such as `DE`,
  or your own proxy URL): the handshake goes through a helper abroad, then the
  QUIC connection migrates to your own line and the exit stays abroad
- gool, gool-classic and mim exit-country selection via `--nat64` (Auto / DE / NL / GB / FI / US / off)
- MASQUE SNI list (`--masque-sni`), endpoint scan profile, obfuscation
  (`--noize`) profile
- Live core log view, persistent identity (`--config` in app storage)

## TGIR0 options

Choose the mode before opening a group. Save and reconnect to apply changes.
Auto probes MASQUE transports. For mim choose HTTP/3 or HTTP/2.
Gateway and scan controls cover IPv6 ingress, inner NAT64 and NAT64 handoff.
A custom inner specification overrides the country chips. Bootstrap and NAT64
handoff override the country picker and are mutually exclusive.
HTTP/2 fragmentation, TLS, QUIC, WireGuard, scan limits and rotating logs
are optional. Direct routes bypass VPN protection. DNS preferences apply to
core lookups. Android still sends DNS packets through the VPN to its configured
resolvers. Domain rules require the core to know the domain.
Network diagnostics actively probe the network and can display IP addresses.
Ephemeral mode covers core state only. App preferences and helper data persist.

## Use

1. Install the arm64 APK from the matching Actions run.
2. On HyperOS/MIUI, enable **Autostart** for the app and set battery usage to
   **unrestricted** — otherwise Android may refuse to start the VPN service.
3. Pick a mode (default: MASQUE HTTP/3 with handshake-via `DE`), tap **Start**,
   grant the VPN permission.
4. Verify the exit IP/country (e.g. https://www.cloudflare.com/cdn-cgi/trace
   should show `warp=on` and the chosen exit country).
5. Tap **Stop** to disconnect.

## Build

GitHub Actions builds TGIR0/Aether at 52e295cb8e7999808fd971a109df711d9fa210b8
using cargo-ndk and the upstream Android helper scripts. It verifies the
hev-socks5-tunnel AAR and the APK signature. Fork builds without a signing
secret use a temporary debug key and cannot update differently signed APKs.
Tags require the stable key. The runtime helpers (psiphon-tunnel-core for `--handshake-via`, lyrebird for Tor
bridges) are packaged alongside the core and wired up via
`AETHER_PSIPHON_BIN` / `AETHER_TOR_PT`.

## Licence

AGPL-3.0, same as Aether. See `LICENSE`. The Aether core is by
[CluvexStudio](https://github.com/CluvexStudio/Aether); this app is an
independent client shell around the TGIR0 build. hev-socks5-tunnel is MIT
licensed (see `THIRD_PARTY.md`).

## Local services and files

Optional services listen on loopback. DNS and Fake-IP require a client pointed at
the selected port. The control API uses a bearer token. Any local app can reach
loopback, so protect the SOCKS listener with a unique user:password pair.
The VPN bridge receives matching credentials. Values are saved in private app
storage, not encrypted separately. Reset a group and reconnect to remove its
generated inputs. Only paste trusted profiles, which can configure additional
listeners independently. Android uses VpnService instead of desktop TUN drivers.
