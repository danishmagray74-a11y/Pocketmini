# Validation and reproduction

## Results

The signed, non-debuggable APK installed successfully at 360×640 and 160 dpi. The release and debug builds each passed all 28 instrumentation checks. The release used a local Android debug signing certificate. APK Signature Scheme v2 and v3 verification and zip alignment passed. Android Lint reported no issues. See [release results](verification/android-release.txt), [signature and file digest](verification/signature.txt), [lint report](verification/lint.txt), [Start Page](verification/start-360.png) and [Menu](verification/menu-360.png).

## Android

The build host used JDK 17, Gradle 8.11.1, Android Gradle Plugin 8.9.2, SDK 35 and Build Tools 35.0.0. The Android runtime was an Android 10 x86 AOSP emulator in software CPU and graphics mode, with Android System WebView 74.0.3729.185. This is a legacy test runtime. Use a current supported WebView for normal browsing.

The standalone test suite runs against the actual app with a loopback HTTP fixture. It opens an Activity and drives native views and browser operations. **Use a disposable emulator profile** because it changes settings, the ninth Speed Dial slot and browsing records. It also queues a temporary local download. It needs no third-party test library.

```sh
./gradlew assembleDebug assembleDebugAndroidTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r org.pocketmini.browser.test/org.pocketmini.browser.BrowserChecks
```

Both APKs must have the same signer. For a local rebuild, use the two APKs produced together. The runner prints ALL PASSED on success. It returns Android RESULT_OK (instrumentation code -1). The script is intended for API 29 or later where no runtime storage prompt is needed for Downloads.

The suite covers opening menus and the search dialog, URL handling, editing a dial, address entry, starting and cancelling a delayed load, JavaScript, local history, bookmarking, D-pad movement, scrolling, finding two matches, writing MHTML, page navigation, switching tabs, desktop user agent, simulated tap-to-zoom, download queue and list, keypad, full screen, successful delayed load, reopening the archive with the source server shut down, and image/cache flags for low bandwidth. See the [Android debug results](verification/android-debug.txt) and [reader tests](verification/reader.txt).

The local service waits five seconds before replying to the slow route. This checks high latency and cancellation. It does not reproduce sustained low throughput, radio handover or packet loss. The download assertions verify queueing and the manager list. They do not establish successful transfer and external opening of every file type.

## Live website and display checks

- A normal app build loaded [example.com over HTTP](http://example.com/) on the emulator. When the Android guest lacked the cloud proxy's issuing CA, HTTPS was rejected. Certificate exceptions were never accepted in application code.
- A separate, temporary build with a different application ID and a debug-only trust anchor for the cloud proxy rendered [example.com](https://example.com/) and [Hacker News](https://news.ycombinator.com/) over HTTPS. Its configuration, certificate and APK are excluded from the project and delivery. The delivered APK relies on Android's ordinary system trust. Public HTTPS success in this environment was verified only with that isolated build.
- The 480×800 display at 200 dpi was used for the initial app checks and menu inspection. The isolated network test used 540×1080 at 240 dpi. These are emulator display configurations on the same Android version. Recorded screens include [480 px Start Page](verification/start-480.png), [540 px Start Page](verification/start-540.png), [Example Domain](verification/https-example.png) and [Hacker News](verification/https-news.png).

No physical feature phone, hardware numeric keypad, modern Android 15/16 runtime or OEM-specific WebView was available. Exact pixel matches, all website layouts, site-specific authentication, and performance on real hardware remain unverified. The emulator's software CPU is unsuitable for measuring real launch time or scrolling performance.

## Optional backend

From the reader folder, install requirements and run `python -m unittest -v`. Three tests check allowed HTTPS destinations, disallowed modes, text, links, script removal, image suppression and each JPEG size. A temporary local HTTP listener also processed live HTTPS pages using quality 0. The table records one run without images. Sizes are bytes, and results vary with content.

| Page | HTML body | Gzip reader response |
| --- | ---: | ---: |
| example.com | 577 | 177 |
| news.ycombinator.com | 32,218 | 3,537 |
| en.wikipedia.org/wiki/Web_browser | 421,847 | 25,898 |

These comparisons exclude headers and omitted resources. The service drops markup and active content. Ordinary browsers may already receive compressed HTML. The table is not a projection of savings on an ordinary phone. The backend and Android client were checked separately. No public reader instance was deployed or tested end to end from the handset.
