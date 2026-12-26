# PureCast

PureCast is an Android application for sending original photos and videos from phones to Smart TVs over the local Wi-Fi network.

## Platform scope

- Android only. No iOS application or iOS build is planned in the current scope.
- Target phone families: Samsung Galaxy, Xiaomi and Redmi.
- The same Android APK runs on all three families. Brand detection is used for diagnostics; the transfer implementation is manufacturer-neutral.
- Other compatible Android phones are not blocked.
- Multiple Android phones can contribute to a temporary shared queue on the same Wi-Fi network. One phone hosts the session and controls DLNA playback; each sender keeps and streams its own original media. Shared sessions cap membership at 16 phones, rate-limit incorrect invite codes, and bound rate-limit tracking memory. Shared queue client requests also use the selected Wi-Fi route and bounded JSON response reads.

## Core rule: Direct Play

PureCast does not transcode, recompress, resize, or change the selected media. It serves the selected source URI and asks a compatible DLNA renderer or TV browser to play it. If the TV cannot decode the container, video codec, audio codec, frame rate, or HDR format, playback may fail. PureCast must report that limitation rather than silently lowering quality.

## Current implementation — 0.41.1

- Kotlin + Jetpack Compose, Czech UI, system/light/dark appearance preference saved across app restarts, custom adaptive PureCast launcher icon.
- Sender device detection for Samsung, Xiaomi, Redmi and generic Android.
- TV brand/platform detection from UPnP manufacturer, model and friendly-name information.
- SSDP discovery for UPnP/DLNA MediaRenderer devices across common UPnP search targets, preferring the active Wi-Fi route when multiple networks or VPNs are present.
- Phone-side UPnP AV MediaServer with ContentDirectory browsing, local-network GENA subscription notifications and original-file HTTP delivery; the TV can browse the PureCast phone library itself.
- Saved TV list stores stable UPnP UDN identifiers and display metadata locally, refreshes names on discovery and restores the previous or first saved TV without persisting stale IP addresses or control URLs.
- Secure XML parsing and optional UPnP URLBase handling.
- AVTransport play, pause, resume, stop, seek, playback-state and position queries, with bounded retries for transient Wi-Fi and retryable TV HTTP failures.
- ConnectionManager GetProtocolInfo parsing with conservative MIME-type compatibility reporting; DLNA SOAP commands use the active Wi-Fi network when available.
- Local HTTP streaming of the original selected URI with byte-range support, Wi-Fi-interface binding, bounded client concurrency, validated MIME response headers and active-connection cleanup.
- TV browser fallback page with responsive playback UI, video MIME hints and actual image load/error feedback including decoded dimensions. Video playback automatically retries transient browser network errors up to three times and attempts to restore the previous play position without transcoding.
- TV-browser pairing supports both manual six-digit entry and a TV-displayed QR code. Scanning the QR with the phone camera opens the PureCast app through a validated deep link and pairs automatically; codes expire after five minutes and lock after five failed attempts.
- After pairing, the phone can remotely play, pause and stop the browser video over the same local Wi-Fi connection.
- Foreground media-playback service to keep streaming active when the app is backgrounded or the display turns off.
- Android Photo Picker plus a multi-select Android document picker for image/video files and less common formats, with persistent URI permission where supported. Non-media documents are skipped and cannot be sent to the TV or added to playback queues.
- Media selection is capped at 150 photos and videos combined before provider metadata is queried; duplicate and over-limit URIs are filtered early, optional metadata reads are batched conservatively, and thumbnail decode failures fall back to lightweight media placeholders.
- Optional full gallery access using Android runtime permissions, requested only after the user taps the gallery access control.
- Permission-aware MediaStore gallery browsing with full, selected-only, images-only, videos-only and denied states; Android 14+ selected-photo access is supported.
- Gallery import queries Android image and video collections independently, tolerates provider-specific query failures and merges the results by newest date before applying the scan limit.
- A clear in-app permission explanation, a live permission status label, a gallery refresh action and a shortcut to Android app settings. The Photo Picker and document picker remain usable when gallery access is denied.
- Image MIME recognition by extension for JPG/JPEG, PNG/APNG, GIF, WebP, HEIC/HEIF, AVIF, JPEG XL, TIFF, BMP, SVG, JPEG 2000, OpenEXR, DDS, KTX/KTX2, FITS, QOI, and camera RAW formats.
- Original image MIME types are retained for DLNA and TV-browser requests; known extensions take precedence over generic or incorrect provider MIME labels. Provider MIME parameters are stripped before HTTP and DLNA metadata are generated.
- Modern image thumbnails and image dimensions use Android ImageDecoder on API 28+ with bounded decode sizes, falling back to BitmapFactory if the platform's modern decoder fails; older Android versions use BitmapFactory for formats available on that system.
- Image and video thumbnail previews are loaded lazily. Display-only previews use an 8 MiB LRU cache that is released under Android memory pressure; on Android versions without reliable provider video thumbnails, PureCast shows a placeholder instead of invoking a native video decoder. Original media used for TV playback remains untouched.
- Separate photo/video gallery filters with live counts and an adaptive grid of media cards; the hero header appears only on the Gallery screen.
- Dedicated Settings screen for the saved appearance preference, current gallery permission status, Android app-permission settings shortcut and installed app version.
- Ambient Mode digital photo frame with a timed slideshow, optional repeat and shuffle, selectable display styles and direct DLNA or TV-browser presentation.
- Ambient presentations support photos, videos or mixed playlists. Photos advance on a configurable timer; videos advance only after the TV reports completion or the TV browser fires the video `ended` event.
- Smart Photo Collages with two-to-six-photo layouts; the collage is rendered as a separate temporary JPEG and original photos remain unchanged.
- Common video containers are identified by extension when Android providers return a generic or incorrect MIME type; original media bytes remain unchanged.
- Dedicated bottom navigation for Gallery, TV, Playback, Shared Queue and Settings, with separate app sections and photo/video filters.
- Gallery search by filename and photo/video filters.
- Media library sorting by newest available modification date, filename and file size, with unknown metadata kept at the end.
- Album filters based on Android MediaStore bucket names when the content provider exposes them; document-picker items without album metadata remain available under all albums.
- Media selection reads provider metadata on a background dispatcher, applies the library limit before opening URIs and isolates individual provider failures.
- Gallery previews use downsampled Android provider thumbnails on Android 10+; unavailable previews show a placeholder instead of parsing the source during selection.
- Technical metadata is inspected only when the user taps Info on an individual card, so importing a selection does not launch native video parsers for every file.
- Unit tests for HTTP range handling, bounded network response reads, invite-code rate limiting and expiry, UPnP time values, DLNA MIME profiles and sender/receiver brand classification.
- GitHub Actions CI builds and verifies debug, R8-optimized and unminified release variants internally.
- CI checks that DLNA commands, local media routes and shared-queue API endpoints survive release packaging.
- CI publishes exactly one installable artifact: `PureCast-Android`, containing a single standalone `PureCast.apk`.
- The published APK uses the unminified release configuration as a conservative full-size distribution build. Comparison variants are internal CI checks, not separate user downloads.

## Shared queue requirements and limitations

- All phones and the TV must use the same trusted, non-guest Wi-Fi network without client/AP isolation.
- The host app must remain running. A sender phone must remain available while its queued item is being played; force-stop, process termination or a network change can break its media URL.
- Shared media URLs expire after six hours. Re-add an item if its link expires.
- The shared session is in memory only. Closing the host app or stopping its process ends the group; reconnecting after a process restart is not supported yet.
- The LAN control API uses HTTP without TLS. The TV-browser pairing code confirms the open browser session, but media URLs remain bearer links. Pair only with people you trust on a private network; do not use the feature on public or untrusted Wi-Fi.
- Shared playback is currently controlled by the host through DLNA. TV-browser playback is not remotely controlled by the shared queue.

## Phone-side DLNA MediaServer

PureCast can also share its currently loaded photo/video library as a UPnP AV MediaServer. This is the pull-based DLNA direction: the television discovers the phone over SSDP, browses its ContentDirectory, and requests the selected original file over local HTTP. This is separate from the existing push-based MediaRenderer playback path and from the webOS browser fallback.

1. Open PureCast and load the photos/videos you want to share on the **Fotky a videa** tab.
2. Open **Televize** and tap **Spustit DLNA MediaServer**.
3. On an LG TV, open **Home → Konektor zařízení → Chytrý telefon → Sdílení obsahu → Kabelová síť LAN / Wi-Fi**. Other TV vendors may expose the DLNA browser under Media, Home Network, or Source.
4. Browse the **PureCast – telefon** server and open the Fotografie or Videa folder.
5. Stop sharing in PureCast when finished. Only the library snapshot selected at server start is shared; stop and start again after changing the selection.

The server advertises UPnP rootdevice, MediaServer, ContentDirectory and ConnectionManager targets. It supports ContentDirectory Browse, paged results, metadata, SSDP alive/byebye and M-SEARCH, plus original HTTP resources with single-byte-range responses. It does not transcode or recompress files. The TV still needs to decode the actual image/video container, codec, resolution, frame rate and HDR profile.

While sharing is enabled, devices on the same local network may discover the server and browse the selected library. Use a trusted home network and stop sharing when it is no longer needed. The feature has automated protocol/unit coverage but still requires physical testing on each TV model and firmware; CI success is not proof of hardware interoperability. SSDP multicast filtering between Ethernet and Wi-Fi can also prevent discovery even when both devices have addresses in the same subnet.

## Receiver interoperability

- Samsung Smart TVs: try DLNA/UPnP AVTransport when exposed; otherwise use the TV web-browser route when supported by the model and browser.
- LG webOS TVs: try DLNA/UPnP AVTransport when exposed; otherwise use the TV web-browser route.
- Other Smart TVs: use standard DLNA/UPnP or browser playback when available.

Samsung Smart TVs from 2016 onward use the Tizen platform, but codec and media support differs between model groups and years. A detected Samsung brand is not a blanket guarantee that every media type or control command will work.

## Requirements

- Android Studio with Android SDK Platform 36 installed.
- JDK 17 or newer supported by the selected Android Gradle Plugin.
- Phone and TV on the same non-guest Wi-Fi network. Client isolation, VPNs and router multicast filtering can block discovery or playback.

## Build

Open this repository in Android Studio and sync the Gradle project, or run:

```bash
gradle :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease :app:assembleUnminified
```

CI creates several internal test builds, but copies only the chosen full-size release build into `app/build/outputs/apk/PureCast.apk` and publishes that one standalone APK. It is signed with a temporary debug certificate for sideload testing; this is not a Play Store signing key.

## Download

The latest successful build is available from [GitHub Actions artifacts](https://github.com/Admiral456/PureCast/actions). Download only `PureCast-Android`. It contains the standalone `PureCast.apk`; no companion APK, data package or separate receiver installation is required.

## Why the optimized APK is small

PureCast does not bundle a video transcoder, codec framework, sample photos, sample videos, downloaded media or large image assets. It serves original files from Android content URIs and asks the TV to decode them. The release APK is therefore mostly app code and a small resource table. R8 removes unused parts of the AndroidX/Compose dependency graph and remains an internal comparison build. The one user-facing APK uses the complete unminified release configuration. CI verifies critical feature markers in both release packages. A small APK is not proof of missing functionality, and adding dummy files to increase its size would not make the app more complete.

## Quality and compatibility notes

- Direct Play preserves the bytes of the original file served by PureCast. It does not guarantee that the TV displays every pixel, frame rate, color format or HDR mode exactly as the source; that depends on the TV decoder and display pipeline.
- DLNA ConnectionManager MIME profiles are only an advertised container/content-type hint. They do not prove support for a particular video/audio codec, frame rate, bitrate, HDR profile or resolution.
- The browser playback page uses the TV browser's own media engine. A browser MIME hint is not proof that a particular codec/bitrate/HDR combination will play.
- UPnP device descriptions, SOAP replies and shared-queue JSON responses are limited to 1 MiB before parsing. Oversized or malformed control-plane responses fail visibly. JPEG XL, SVG, camera RAW, OpenEXR, DDS/KTX, FITS and other less common formats may be passed through without a local thumbnail; display still depends on the TV decoder/browser.
- The HTTP server currently supports single byte ranges; multipart ranges are not implemented.
- Foreground streaming continues while Android keeps the foreground service alive. Battery-saver policies and force-stop can still interrupt it.
- This build targets Android API 36. Before raising target SDK to Android 17/API 37, implement and request the runtime `ACCESS_LOCAL_NETWORK` permission.

## Hardware test status

CI verifies compilation, unit tests and APK packaging. It does **not** prove that a physical Samsung or LG television accepts playback. Samsung publishes model-group-specific decoder specifications, so exact model and firmware testing is required. Android's image decoder support does not guarantee support on the TV.

See [docs/APK-SIZE-AUDIT.md](docs/APK-SIZE-AUDIT.md) for the measured package-size analysis, [docs/DEVICE-COMPATIBILITY.md](docs/DEVICE-COMPATIBILITY.md), [docs/MULTI-PHONE.md](docs/MULTI-PHONE.md), [docs/ROADMAP.md](docs/ROADMAP.md), [docs/PRODUCT_AUDIT.md](docs/PRODUCT_AUDIT.md) and [docs/CHANGELOG.md](docs/CHANGELOG.md).

