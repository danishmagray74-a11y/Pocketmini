# Pocket Mini — Retro Android Browser Inspired by Opera Mini 4.4

Browse with the softkeys, numbered Speed Dial and page cursor of a Java ME (J2ME) phone. Pocket Mini brings those controls to Android 8.0 and newer using native Java views and Android System WebView.

**[Download the Android APK](https://raw.githubusercontent.com/danishmagray74-a11y/Pocketmini/82f1f33dc8990ab8f1c256993fbe189205412f10/PocketMini.apk)** · [Quick guide (PDF)](https://raw.githubusercontent.com/danishmagray74-a11y/Pocketmini/82f1f33dc8990ab8f1c256993fbe189205412f10/PocketMini-Guide.pdf) · [Release notes and checksums](https://github.com/danishmagray74-a11y/Pocketmini/releases/tag/v1.0.0)

Version 1.0 is signed with a test key. See [installation details](#installation) before upgrading.

<p>
  <img src="verification/start-360.png" width="224" alt="Pocket Mini Start Page with numbered Speed Dial and Google search">
  <img src="verification/menu-360.png" width="224" alt="Pocket Mini softkey menu with a blue selection and shortcut numbers">
</p>

Press **5** to switch between page overview and zoom. Use **2, 4, 6 and 8** to scroll, or enable the virtual keypad under **Menu → Tools**. Save pages for offline reading, manage up to eight tabs and choose whether to load images on slow connections.

Pocket Mini is an independent project with original artwork. It has no affiliation with Opera. The app has no advertising, analytics, subscriptions or third-party Android library dependencies.

**Want to contribute?** Try a physical keypad, compare the layout with a period screenshot or test a download on a recent Android phone. The [contribution guide](CONTRIBUTING.md) covers reports and pull requests. See [test results](TESTS.md) and [design references](REFERENCES.md) for current coverage.

## Installation

The supplied PocketMini.apk is a non-debuggable Android release build signed with a local test key. It supports Android 8.0 or newer (API 26+). Open the file on a phone and allow installation from the file manager if prompted, or use `adb install -r PocketMini.apk`. Update Android System WebView for current web compatibility. The APK works without the optional server.

For distribution, create and retain your own signing key. No keystore or passwords are in the project archive. Android requires the same signing identity for upgrades. Switching to an independently signed build requires removal of the existing test app, which deletes its private data.

## Build from source

1. Open the project root containing `settings.gradle` in Android Studio Meerkat 2024.3.1 or a later compatible version.
2. Use JDK 17 for Gradle. Install Android SDK Platform 35, Build Tools 35.0.0 and Platform Tools. Let Studio create local.properties, or set ANDROID_HOME to the SDK directory.
3. Sync Gradle and run the app on a device with a WebView provider. First sync needs network access to Gradle, Google Maven and Maven Central.

The included Gradle 8.11.1 wrapper pins the distribution checksum. The project uses Android Gradle Plugin 8.9.2. From the project root on macOS or Linux, run the commands below. Windows users can substitute gradlew.bat for ./gradlew.

```sh
./gradlew assembleDebug lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Use **Build → Generate Signed Bundle / APK → APK** in Studio to produce an APK signed with your own key. Alternatively, `./gradlew assembleRelease` produces `app/build/outputs/apk/release/app-release-unsigned.apk` for signing with Android Build Tools.

## Using the browser

- **Start Page** has an address field with local suggestions, a separate Google search field, an engine selector, numbered Speed Dial entries, recent visits and links to local collections. Hold a dial row to change or clear it. The Bookmarks menu includes Edit Speed Dial. The news entry opens a directory of news sites.
- **Menu** opens above the softkeys. Use touch, the D-pad, Enter or the numeric keys for the first nine options. Select with the left key or OK and return with Back. Tap the page title to edit the address. Tap the P to open the tab list.
- **Page** has refresh, forward when available, bookmarking, Speed Dial, saving, zoom, find, copying the address and page information. Hold a web link for open, new tab, copy or download. The right softkey stops a load, returns to the previous page or switches to the Start Page.
- **Tabs** supports eight open tabs. The empty Start Page allocates no renderer. Background tabs pause. A tab keeps its WebView when returning to the Start Page. The app is designed for a live session. Android process removal can discard form state, tab history, private reader views and scroll positions.
- **Desktop overview** uses a desktop user agent, wide viewport, WebView overview and tap-to-zoom. Choose Page → Desktop overview for the current page or Settings → New tabs for the default. Mobile is the initial default. Pinch zoom and text sizes from 75% to 200% are supported. Responsive layouts, site viewport rules and WebView versions affect zoom results.
- **Tools** has settings, data counters, downloads, a virtual keypad and full screen. Full screen hides the Android system bars and title while keeping the classic softkeys accessible.
- **Offline** uses private MHTML archives with scripts and network loads disabled on reopening. Open Saved Pages, select the entry, then Read offline. Interactive behavior, some images, protected content and streaming media may be absent. Save from a directly loaded page.
- **Downloads** use Android DownloadManager. Confirm the filename and source before saving. Use Downloads to refresh, open completed files, cancel active transfers or retry. Android 8–9 asks for legacy storage access only when saving. HTTP(S) GET downloads are supported. Blob URLs, POST downloads and files requiring session cookies can fail. Android chooses the viewer.
- **Local data** includes nine customizable Speed Dial slots, bookmarks, the most recent 250 unique history entries, download references, archives, settings and counters. Use Tools → Clear browsing data to clear the history list, WebView cache or cookies and site storage. Removing a completed download from the list leaves its file in Downloads.

## Key map

| Keys | Action |
| --- | --- |
| D-pad and OK | Select a row or move and click the page pointer |
| 1–9 on Start Page or * followed by 1–9 | Speed Dial |
| 2, 4, 6, 8 on pages | Scroll up, left, right, down |
| 5 on pages | Toggle overview and zoom |
| 3 or 9 on pages | Zoom in or out |
| 1 on pages, 0 | Page options, main menu |
| #1, #2, #3 | Address, search, bookmarks |
| #4, #5, #6 | Saved pages, history, bookmark current page |
| #7, #8, #9, #0 | Reload, find, settings, Start Page |
| **, *0, *# | Full screen, help, rotate |

The two-key sequences use a short timeout. Use the on-screen keypad if the physical keyboard lacks star or pound. Text editing uses the Android input method. The cursor moves in fixed increments. Link snapping differs from Opera's server-guided navigation.

## Data, permissions and privacy

Direct browsing uses Android TLS validation. Certificate errors are cancelled. Plain HTTP is supported for legacy pages and marked HTTP in the title. Mixed active and passive content and third-party cookies are blocked. No JavaScript bridge, account sync or permission to record audio, use the camera or read location is included. Sites can use the system document picker for explicitly selected uploads. Camera, microphone and location requests are denied. Safe Browsing is enabled where WebView supports it. Android and visited websites can still provide their own services, cookies or telemetry.

Original image quality is the default. Low and Medium re-encode eligible large, same-origin images **after** download using JavaScript. This can change transparency and page layout. They do not reduce initial network traffic in direct browsing. Off prevents automatic image loads. Low bandwidth switches images off and prefers cached resources. Cache preference can display stale content. Reload requests a fresh copy. Android UID traffic counters are estimates accumulated while the process is active. Other processes, system-managed downloads, process termination and counter resets can affect totals.

**Optional compression** is disabled by default. See [reader/README.md](reader/README.md) for the separately implemented Python service. It returns a gzip-compressed text, link and image representation of allowlisted public pages. The phone reconstructs a restricted document. This differs from Opera's remote rendering, proprietary binary protocol, JavaScript processing and compression infrastructure. No Opera servers, accounts, code or artwork are used. There is no guaranteed savings percentage.

## Project map

| File | Purpose |
| --- | --- |
| Classic.java | Native gradients, hand-drawn glyphs, scroll indicator and controls |
| Chrome.java | Softkeys, keyboard dispatch, menus, forms, progress and screen modes |
| Browser.java | Activity, Start Page, search, tab and page commands |
| Engine.java | WebViews, pointer, navigation, file picking, archives, counters |
| Tools.java | Collections, settings, storage and DownloadManager |
| Library.java | SQLite persistence and URL handling |
| Reader.java | HTTPS reader client, bounded decoding and image resizing |
| app/src/androidTest | Standalone Android instrumentation with a delayed local website |
| reader | Optional server and tests |

See [REFERENCES.md](REFERENCES.md) for design sources and [TESTS.md](TESTS.md) for reproduction steps and limits.
