<p align="center"><img src="docs/icon.svg" width="96" alt="Blockseq icon: three blocks stepping in like an outline"></p>

# Blockseq for Android

[![Release](https://img.shields.io/github/v/release/crome1394/blockseq-android)](https://github.com/crome1394/blockseq-android/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)
[![Kotlin 2.2](https://img.shields.io/badge/kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Android 10+](https://img.shields.io/badge/android-10%2B-3DDC84?logo=android&logoColor=white)](#install)
[![Server: Blockseq](https://img.shields.io/badge/server-Blockseq-16213E)](https://github.com/crome1394/blockseq)
[![No tracking](https://img.shields.io/badge/tracking-none-2ea44f)](ARCHITECTURE.md#privacy)

A native Android app for [Blockseq](https://github.com/crome1394/blockseq),
the self-hosted, Logseq-style outliner. Read and edit your notes on your
phone, straight from your own server.

<p align="center"><img src="docs/screenshots/page.png" width="300" alt="A page with tasks, a table and code"></p>

## Features

| | |
|---|---|
| **Read** | Journals, pages, links, tags, task badges, tables, code and tips; lines join parents and children |
| **Edit** | Tap a block to edit; Enter splits it; a toolbar to indent, move, strike through, add a rule or a picture, above the keyboard or inline above the block (a setting) |
| **Move and add rows** | Press, hold and drag a block (sideways changes its depth); drop it on the bin to delete, with Undo; tap the strip above a block to add a row there |
| **Block menu** | Press and hold: colour, heading, alignment, move, add row above/below, tag, strikethrough, timestamp, copy, share, cut, delete |
| **Page ⋯ menu** | New row (tap, or drag to a place), take a photo, choose a picture, lock or unlock |
| **Top bar** | A Tailscale key (blue connected, amber connecting, grey off) and the padlock (green locked, red unlocked) on Journals and every page |
| **Pictures** | Thumbnails; full screen with zoom, share, save, remove or delete; stays open when the phone turns |
| **Assets** | Every uploaded file, as in the web app: where it is used, filter, only unused, open, download, delete |
| **Left pane** | Sections, Assets, favorites, workbooks, a Tailscale key, Settings and a month calendar (first day of the week is a setting) |
| **Quick capture** | A pencil on Journals for a quick note; a + on Tasks with status and due date; a filter card on Pages |
| **Tasks** | Every open task in one list; tap a badge to step its status |
| **Search** | Full-text search, with the field at the top or bottom |
| **Encrypted blocks** | `#Encrypted` blocks unlock with your password, or your fingerprint once you turn that on, and decrypt on the phone, byte-compatible with the web app |
| **Safe saves** | The server's version check; a conflict offers *Keep mine*, *Use theirs*, or *See the differences* (changed words marked) |
| **Live** | Pages reload when another device saves them; pull down on any page to fetch it again |
| **Tailscale when needed** | Away from home (mobile data or another Wi-Fi), connects Tailscale while the app is open or the widget syncs; disconnects when you leave the app or get home. A key along the top and in the ☰ menu turns it on or off by hand |
| **Paired, not logged in** | The password is used once; the phone gets its own token, revocable on the server |
| **Scratchpad widget** | Your Scratchpad page on the home screen, grouped by day; a + to add notes under any day (or none) with a photo; syncs on a schedule you set; works offline |

## Screenshots

| Journals | Block menu | Page ⋯ menu |
|---|---|---|
| <img src="docs/screenshots/journals.png" width="240" alt="Journals tab"> | <img src="docs/screenshots/block-menu.png" width="240" alt="Block menu"> | <img src="docs/screenshots/page-actions.png" width="240" alt="Page actions menu"> |
| **Left pane** | **Assets** | **Page** |
| <img src="docs/screenshots/menu.png" width="240" alt="Left pane with calendar"> | <img src="docs/screenshots/assets.png" width="240" alt="Assets"> | <img src="docs/screenshots/page.png" width="240" alt="A page"> |

All screenshots use the made-up notes from `tools/demo-server.sh`.

## Install

1. Run a [Blockseq server](https://github.com/crome1394/blockseq) (0.1.0 or later with device pairing) behind HTTPS, with `BLOCKSEQ_PASSWORD` set.
2. Install the APK from the [latest release](https://github.com/crome1394/blockseq-android/releases/latest), or build it yourself (see [Building](#building)).
3. Open it, enter your server address and password, and tap **Pair**.

The phone must reach the server, e.g. on your network or over a VPN such as Tailscale. With Tailscale installed and logged in, the app (and the widget's sync) connects it by itself when the server is out of reach and disconnects it when you leave the app or get home ([how](ARCHITECTURE.md#tailscale)). Only the Scratchpad widget works offline.

## Building

```sh
./gradlew assembleDebug                 # app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest             # unit tests (outline format, tasks, encryption)
tools/install-release.sh                # minified build (~3 MB), signed and installed on the phone
```

Needs JDK 21 and the Android SDK (platform 36). The Gradle wrapper downloads Gradle itself.

## Documentation

| Guide | What's in it |
|---|---|
| [Architecture](ARCHITECTURE.md) | How the app is built, pairing, saving, encryption, privacy |
| [Changelog](CHANGELOG.md) | What changed, by release |
| [Contributing](AGENTS.md) | How to build, test on a phone, and the rules for changes |

## License

[MIT](LICENSE). A clean-room implementation, like the server: no code from Logseq.
