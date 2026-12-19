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

## Integrated core changes

The build applies patches/integration.patch to the pinned TGIR0 tree before
compilation. The patch adapts the following commits, in their original branch
order. It retains TGIR0's raw UDP bootstrap, indexed route engine with proxy
priority, dual-stack identity format and adaptive QUIC keepalive.

- [301f9be](https://github.com/patterniha/Aether/commit/301f9be378237e076f63f67b57a9cf4e45b5cada) handoff: take IPv6 gateways and -6 as well
- [8e95ace](https://github.com/patterniha/Aether/commit/8e95ace78b912605618f415367723e8ce71f9a99) psiphon: add --psiphon-tactics to turn psiphon's tactics on or off
- [1c2a42b](https://github.com/yfarrokhi/Aether/commit/1c2a42bf90bc04c3f25da0c1aaac232f09abb7b2) handoff: allow opt-in release of the regional helper after HTTP/3 settlement
- [2d47330](https://github.com/mmdamh/Aether/commit/2d473304ddf468c134890adc9796c06b22cc0c95) handoff: --handshake-via nat64, a handshake abroad with no helper
- [bb4f93c](https://github.com/mmdamh/Aether/commit/bb4f93cfab270d56f663ae4f1588c08af42e41cd) cli: --sni-check, one real MASQUE connection per server name with its time
- [465d3e0](https://github.com/mmdamh/Aether/commit/465d3e0116d89395b8d5e3a319babdfc16cd3491) handoff: psiphon stands in when both German NAT64s fail, name the NAT64 in the log, more of them by name
- [7719391](https://github.com/mmdamh/Aether/commit/771939173ca11e2871e7cc208d2ce2894537f162) Lower CPU use of routing rules and the data plane
- [9dbd1e5](https://github.com/mmdamh/Aether/commit/9dbd1e5ee6d495abe6b09ef85c4bb52c54560dec) wireguard: hand the handshake over to this line, through a SOCKS5 helper
- [20c3cc8](https://github.com/mmdamh/Aether/commit/20c3cc88bcea66f6d5b9daca3fecea60783fa05a) wireguard: let a public NAT64 carry the handshake handoff too
- [9cc6138](https://github.com/mmdamh/Aether/commit/9cc613866d964a6966ea6e6f92f212e96cb9eca7) wireguard: move to this line by a second handshake, not by roaming
- [bcf780f](https://github.com/mmdamh/Aether/commit/bcf780fb0e0a93e6613a40be3a6260cd2839c67c) wireguard: keep the session when it moves to this line, a second handshake only on request
- [49d8c5e](https://github.com/mmdamh/Aether/commit/49d8c5ed9ebcbbe3a029f37eb7f7b50db9c219d0) Revert the WireGuard handshake handoff
- [7cd828e](https://github.com/mmdamh/Aether/commit/7cd828e96b67d4b4ecbe83bd445cfdf406ff0f4f) quic: say why a tunnel that was up ended
- [6aa6c72](https://github.com/mmdamh/Aether/commit/6aa6c7214e6e168fbd46bf9d31aa4da03e25bae7) idle: log real UDP buffer sizes once; env-tunable H3 keepalive and netstack idle tick

The WireGuard handoff series ends with its explicit revert (49d8c5e).
Region and proxy handoff support both IP families. NAT64 handoff needs
IPv4 destinations. DE-only NAT64 may start Psiphon after two failures.
Gateway and scan includes Psiphon tactics and optional helper release.
Check SNI latency uses real MASQUE requests. VPN and power includes
network idle timing, H3 keepalive and an experimental direct VpnService
descriptor path. Native mode excludes the application UID, like hev, and
sends the descriptor to a same-UID launcher. Keep the default bridge if
the device does not support native TUN. Desktop drivers are not used.

## VPN and power

Open **TGIR0 options → VPN and power**, choose a TUN engine, save and reconnect.
The default **hev** and optional **Zeptun** forward IPv4 packets to Aether's
local SOCKS5 listener with matching credentials and MTU. **Native** passes
the TUN descriptor directly to Aether. Previously saved native selections
are retained. Only one engine is active per connection.

**Turn off battery optimization** opens Android's exemption prompt. Android
requires device-owner confirmation. The button reflects the current status
when returning from Settings. If the prompt is unavailable the app opens
the system battery list or the app details page. This setting does not
override vendor-specific background process limits.
