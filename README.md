# AirLink

Proximity file sharing for Android. AirLink finds other devices on the same
Wi-Fi and lets you send any type of file to them directly — no accounts, no
cloud upload, no pairing codes.

## Download

Grab the signed APK from the latest release:

**[Download AirLink 1.0.2](https://github.com/CodyEdwin/airlink/releases/latest/download/AirLink-1.0.2.apk)**

Requires Android 10 or newer.

## What it does

- **Shows people nearby** — every device with AirLink open on the same Wi-Fi
  appears in a live list.
- **Tap a person, pick files, send** — the receiver gets an accept/decline
  prompt, then watches live progress.
- **Works from any app** — AirLink registers in Android's share sheet. In
  Chrome, a file manager, Photos, or any app: **Share → AirLink**.
- **Any file type** — documents, photos, videos, APKs, archives; multiple files
  at once.
- **Saves to Downloads/AirLink** — received files are published to
  `Downloads/AirLink` using MediaStore, so no storage permission is needed.
- **Private by design** — bytes travel device-to-device over the local network
  and are never uploaded to a server.

## Install

Download the signed APK from the latest release, or build it locally:

```bash
./build.sh assembleRelease
```

The APK lands in `app/build/outputs/apk/release/app-release.apk`. For a debug
build run `./build.sh` (defaults to `assembleDebug`).

The build script detects ARM64 hosts and points AGP at the SDK's native
`aapt2` (AGP's bundled default is x86_64). It expects JDK 17 and Android SDK 34
with build-tools 35.0.1. Local release signing reads an optional, gitignored
`keystore.properties` with `storeFile`, `storePassword`, `keyAlias`, and
`keyPassword`.

## How it works

- **Discovery** — each app sends a small JSON beacon over UDP every 1.5 s to
  port `47821`, using broadcast, the subnet-directed broadcast, and multicast
  `224.0.0.167`. Peers expire after 6.5 s without a beacon. If broadcast or
  multicast is filtered, a unicast sweep of the local subnet and rate-limited
  direct replies still find peers. This matters on Android hotspots, where the
  host's broadcasts often do not reach clients.
- **Transfer** — each app runs a TCP server on a random port advertised in its
  beacon. The sender connects, sends a JSON offer, and waits for the receiver
  to accept. Control messages are JSON lines; file payloads are streamed raw
  with 128 KB buffers. The receiver writes through MediaStore with
  `IS_PENDING` set, so half-finished transfers never appear as valid files.
- **Sharing** — `ACTION_SEND` / `ACTION_SEND_MULTIPLE` filters with `*/*`
  receive files from other apps. Shared text is turned into a small text file.

## Requirements and limits

- Both devices must be on the **same Wi-Fi network** and have AirLink **open**
  to appear in each other's lists.
- On an Android hotspot, install **1.0.2 or newer on both phones**. The hotspot
  host replies with unicast so clients can see it; the host usually sees clients
  already.
- Some public/hotel Wi-Fi networks enable client isolation, which blocks all
  device-to-device traffic; AirLink cannot work on those networks.
- Receiver must accept each request. Requests auto-decline after 55 seconds.
- Transfers use the local network directly; they are not end-to-end encrypted
  beyond Wi-Fi's own protections. Only accept files from people you trust.
- Tested target: Android 10+ (minSdk 29), built against API 34.

## Project layout

```
app/src/main/java/app/airlink/
  MainActivity.kt              edge-to-edge Compose host + share intent handling
  data/Models.kt               peers, files, transfer UI models
  net/PeerDiscovery.kt         UDP beacon + peer expiry
  net/FileReceiverServer.kt    TCP offers, accept gate, MediaStore writes
  net/FileSender.kt            TCP offers, streaming upload, progress
  vm/MainViewModel.kt          app state, staging, transfer orchestration
  ui/                          theme, components, screens, bottom sheets
```
