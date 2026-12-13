# Contributing to Pocket Mini

If you remember browsing on a Java phone, try using Pocket Mini without touching the page. Can you reach a link, switch tabs and get back to Speed Dial with the keypad alone? A short report of the first place you get stuck can help.

## Useful first contributions

- **Keypad navigation** — Try a physical D-pad, a Bluetooth keyboard or the virtual keypad. Include the exact key sequence and whether an input field had focus.
- **Visual references** — Link to a dated Opera Mini 4.4 screenshot and identify the phone, resolution and skin if known. Compare it with a screenshot of Pocket Mini. Use original artwork for proposed fixes.
- **Android compatibility** — Test a public download, saved page or zoom gesture on a recent Android version. Report the Android System WebView version and screen dimensions.
- **Data usage** — Compare the same public page with images on and off. Record the cache state, image setting and whether the optional reader was enabled.

## Report a bug

Open a GitHub issue with the device model, Android and WebView versions, expected result, actual result and steps to reproduce. Include the app version and a public example page if possible. Remove private browsing activity, credentials, query tokens and personal information from logs and screenshots. Keep sensitive security details out of public issues.

## Submit a change

1. Fork the repository, clone your fork and create a branch for one change.
2. Follow the [build instructions](README.md#build-from-source). Run `./gradlew assembleDebug lintDebug` for Android changes. See [TESTS.md](TESTS.md) for the emulator checks and the test profile warning.
3. For reader changes, follow [the reader setup](reader/README.md) and run `python -m unittest -v` from the reader directory.
4. Open a pull request explaining what changed and how you tested it. For interface changes, include before and after screenshots at the same resolution.

Keep the native controls compact and usable with both keys and touch. Explain the size and performance cost of new dependencies. Leave signing keys, local SDK paths, test certificates and generated APKs out of source commits.
