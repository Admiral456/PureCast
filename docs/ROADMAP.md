# PureCast roadmap

## 0.41.0 — optional Android system Cast handoff
- Try Android's Wi-Fi Display settings action first, then fall back to the generic system Cast settings action.
- Keep this optional and manufacturer-dependent; PureCast does not pretend to add Miracast support to phones that lack it.
- Preserve DLNA/UPnP Direct Play and LG webOS browser playback as the normal cross-device media paths.

## 0.29.0 — LG webOS one-tap playback
- Discover LG webOS TVs through the dedicated SSDP service target.
- Pair the phone with the TV once, then reuse the local client key.
- Launch the TV browser with the generated PureCast media or Ambient Mode URL.
- Keep manual browser opening as a fallback and preserve Direct Play.

## 0.28.0 — Mixed photo and video Ambient presentations
- Allow Ambient Mode to include photos only, videos only, or a mixed playlist.
- Advance photos using the configured interval and advance videos only when the TV reports completion or the browser video element fires `ended`.
- Pause and resume active DLNA video playback with the presentation controls.
- Preserve original media URIs and bytes; no video transcoding or thumbnail re-encoding is used in the presentation.
- Add policy tests for media-mode selection and video-completion detection.


## 0.27.0 — Ambient Mode and Smart Photo Collages
- Add timed photo rotation for DLNA renderers, including pause/resume, repeat and shuffle.
- Add a dedicated TV-browser Ambient page with slideshow controls, progress, clock and selectable visual styles.
- Generate temporary photo collage images with 2, 3, 4 and 6-photo layouts, plus featured and automatic layouts.
- Keep the original photos unchanged; only the derived collage is rendered as a separate temporary JPEG.
- Add deterministic layout-planner unit tests and preserve TV codec/renderer compatibility caveats.
- Include expanded video MIME recognition and the 0.26.0 appearance/settings work in the cumulative release.


## 0.26.0 — user-controlled appearance and settings
- Add a Settings screen with saved System, Light and Dark appearance modes.
- Keep gallery permission status and the Android app-permission shortcut available from Settings.
- Show the installed app version and explain local direct-play behavior.
- Cover appearance selection and fallback behavior with unit tests.
- Return `416 Range Not Satisfiable` for byte-range requests against known empty media.
- Test range response decisions for valid, malformed and unknown-length resources.
- Test byte-for-byte stream copies and handling of providers with no-op skips, zero-byte reads or early EOF.

## 0.24.0 — Safe cached gallery thumbnails
- Skip native video-frame decoding for gallery previews; on Android versions without provider video thumbnails, show a placeholder instead of invoking OEM codecs.
- Cache only display thumbnails in an 8 MiB LRU cache; original media and TV streaming remain untouched.
- Release cached previews when Android reports memory pressure or a low-memory callback.
- Test thumbnail bounds, cache budget and memory-trim policy.

## Milestone 0 — Android cross-brand foundation

- [x] Android/Kotlin/Jetpack Compose application; no iOS target.
- [x] Brand-neutral Android sender for Samsung, Xiaomi and Redmi families.
- [x] Sender phone brand/model identification for diagnostics.
- [x] TV brand/platform classification from UPnP descriptions.
- [x] Czech light/dark UI.
- [x] Saved System, Light and Dark appearance choices in a dedicated Settings screen.
- [x] Show current gallery permission state and link to Android app-permission settings.
- [x] Photo Picker selection and URI permission retention where supported.
- [x] Version-aware gallery runtime permissions for Android 12 and older, Android 13, and Android 14+.
- [x] Query image and video MediaStore collections independently, merge by date and isolate provider failures.
- [x] Android 14+ selected-photo and video access, including full, limited, images-only and videos-only states.
- [x] In-app gallery permission rationale, status, gallery loading and shortcut to app permission settings.
- [x] Keep Photo Picker and document picker available when broad gallery access is denied.
- [x] SSDP discovery for UPnP MediaRenderer devices.
- [x] Prefer active Wi-Fi route for SSDP requests and TV-description retrieval.
- [x] Prefer an active Wi-Fi IPv4 address when creating TV playback links.
- [x] Secure device-description XML parsing and optional URLBase resolution.
- [x] AVTransport SetAVTransportURI, Play, Pause, Stop, Seek and state/position queries.
- [x] ConnectionManager GetProtocolInfo and conservative MIME-profile compatibility evaluation.
- [x] Original-source local HTTP streaming with byte-range support.
- [x] TV browser fallback page with responsive controls and browser MIME support hint.
- [x] Short, random, URL-safe media tokens for TV playback URLs.
- [x] Foreground playback service and persistent playback notification.
- [x] Image/video technical metadata inspection.
- [x] Progressive metadata inspection and cancellation of stale gallery inspection work.
- [x] Thumbnail previews for images and videos.
- [x] Lazy gallery item rendering to limit simultaneous thumbnail decoding.
- [x] Filename search and photo/video type filters.
- [x] Separate photography and video views with live counts and adaptive thumbnail grid cards.
- [x] Memory-conscious thumbnail decoding for older Android versions.
- [x] Unit tests for byte ranges, UPnP time values, MIME compatibility, media filters, media tokens and brand classification.
- [x] GitHub Actions tests, debug and release APK builds, with APK package verification.
- [x] APK smoke checks for DLNA commands, streaming paths, shared-queue API routes and playback UI markers.
- [x] Publish exactly one standalone PureCast APK; keep comparison builds internal to CI.
- [x] Add adaptive, round and monochrome PureCast launcher icons, verified inside the APK.
- [x] Add an extension-to-MIME catalog for modern web formats, HEIF/HEIC, AVIF, JPEG XL, TIFF, SVG, JPEG 2000 and camera RAW.
- [x] Add Android document picker for less common image formats alongside Photo Picker.
- [x] Use bounded Android ImageDecoder thumbnails and dimensions for platform-supported formats, with BitmapFactory fallback.
- [x] Normalize MIME types and DLNA protocolInfo parameters before compatibility checks.
- [x] Add actual image load/error feedback and decoded dimensions to the TV-browser player.
- [x] Skip non-image and non-video documents from the document picker.
- [x] Apply the media library limit before querying provider metadata and deduplicate selected document URIs before opening them.
- [x] Persist document URI grants and read provider metadata on IO, isolating individual URI failures.
- [x] Share a bounded concurrency gate between gallery previews and requested metadata inspection.
- [x] Use platform-managed downsampled thumbnails on Android 10+ and show placeholders when safe previews are unavailable.
- [x] Defer native video metadata parsing until the user requests details for an individual card.
- [x] Bound legacy video-frame thumbnails and keep preview/metadata allocation failures from interrupting media selection.
- [x] Route DLNA SOAP commands and shared-queue client requests over the active Wi-Fi network when available.
- [x] Fail clearly if the SSDP multicast socket cannot bind to the selected Wi-Fi network.
- [x] Limit UPnP device descriptions, SOAP replies and shared-queue JSON replies to 1 MiB before parsing.
- [x] Verify TV-browser image element wiring in the packaged APK.
- [x] Validate MIME values before using them in HTTP response headers and TV-browser attributes.
- [x] Enforce strict unsigned-decimal syntax for HTTP byte ranges.

## Milestone 1 — Samsung and LG real-device interoperability

- [ ] Test discovery and playback on Samsung Tizen Smart TVs from more than one model year.
- [ ] Test discovery and playback on LG 55UJ7507.
- [ ] Capture real SSDP replies and UPnP service descriptions from Samsung and LG firmware.
- [ ] Verify Samsung and LG browser fallback with JPEG and H.264/AAC MP4.
- [ ] Verify supported HEVC/HDR and high-FPS sample files only against each model's published decoder spec.
- [ ] Verify pause, seek, stop and background streaming on physical hardware.
- [ ] Add model-specific workarounds only when supported by captured device responses or repeatable tests.

## Milestone 2 — multi-phone and library features

- [x] Allow multiple Android phone brands to run the same APK.
- [x] Gallery with image/video thumbnails, filename search and media-type filters.
- [x] Local playback queue with add/remove, reorder, start-from-beginning, previous and next controls.
- [x] Queue navigation stops at the first/last item and is covered by unit tests.
- [x] Album filtering from Android MediaStore bucket metadata when available.
- [x] Sort media by newest available modification date, name, largest size and smallest size.
- [x] Shared local group queue synchronized between Android phones on the same Wi-Fi, with host-only playback/reorder/remove permissions.
- [x] Shared queue previous/next navigation and stop-at-boundaries behavior.
- [x] Show sender identity for items submitted to a shared queue.
- [x] Pair participants using a short invite code and issue per-participant high-entropy access tokens.
- [x] Rate-limit incorrect invite codes with bounded per-IP tracking, expiry and unit tests; cap shared sessions at 16 participants.
- [x] Validate shared media URLs as private IPv4 PureCast media-token endpoints.
- [x] Save DLNA televisions by stable UPnP UDN and restore the selected or first saved television after network discovery.
- [ ] Improve per-device compatibility profiles from actual UPnP protocolInfo and test results.
- [ ] Improve friendly error explanations for Wi-Fi isolation, unsupported format and expired file URI access.

## Milestone 3 — robust streaming and security

- [x] Prefer Wi-Fi rather than mobile/VPN routes for TV discovery and local playback URLs when available.
- [x] Retry transient DLNA control-plane network failures with bounded backoff and re-resolve the active Wi-Fi network per attempt.
- [x] Retry transient TV-browser media network errors up to three times and restore the prior video position when the browser permits it.
- [ ] Add large-file, slow-network and interrupted-transfer stress tests.
- [ ] Add explicit media server access revocation and token refresh.
- [x] Revoke a participant token and remove their submitted items when they explicitly leave the group.
- [x] Add one-time six-digit pairing codes for TV-browser sessions, with five-minute expiry, a five-attempt lockout and phone-side confirmation.
- [x] Add paired TV-browser remote commands for play, pause and stop over the local Wi-Fi connection.
- [x] Add TV-browser QR-code pairing with a validated Android deep link and automatic one-time-code verification.
- [ ] Add persistent TV-browser sessions and host-initiated participant removal.
- [ ] Add integration tests for the shared-queue HTTP server/client and multi-phone media streaming.
- [x] Keep shared playback controls visible when the currently playing item was added by another phone.
- [x] Keep the host's foreground service active while its shared queue session is connected.
- [ ] Validate all request paths, content ranges and response headers with integration tests.
- [x] Bind the shared queue coordinator to the active Wi-Fi IPv4 interface rather than all interfaces.
- [ ] Before targeting Android API 37, declare and request ACCESS_LOCAL_NETWORK.

## Release acceptance checks

1. Samsung Galaxy, Xiaomi and Redmi phones run the same Android APK.
2. A Samsung or LG TV is discovered when it exposes a controllable DLNA renderer, or the user receives a clear browser fallback route.
3. A selected media file is served byte-for-byte; no transcoder is present in the pipeline.
4. HEAD and GET requests return correct MIME type and length where known.
5. Range requests return 206 with a valid Content-Range.
6. Unsupported formats fail visibly rather than silently lowering quality.
7. Streaming continues while the app is backgrounded with its foreground service active.
8. Device-specific support claims are backed by tests on the actual TV model and firmware.

