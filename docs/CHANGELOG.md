# Changelog

## 0.41.0
- Added an optional shortcut to Android's Wi-Fi Display settings (Miracast when exposed by the manufacturer), falling back to generic system Cast settings.
- Kept system display handoff separate from PureCast Direct Play; phones without either settings screen continue to use DLNA or LG webOS playback.
- Added a clear fallback message when neither Android settings screen is available.

## 0.29.0
- Added LG webOS television discovery over SSDP.
- Added one-time webOS pairing with a locally stored client key.
- Opened the PureCast browser player and Ambient Mode on a selected LG webOS TV directly from the phone.
- Kept the manual TV-browser URL as a fallback and preserved original media streams.

## 0.28.0
- Expanded Ambient Mode to photos, videos or a mixed playlist.
- Photos advance on the selected timer; videos play until completion before the next item starts.
- Added video pause/resume support to DLNA Ambient presentations.
- Added unit tests for media selection modes and TV-reported video completion.


## 0.27.0
- Added Ambient Mode for timed photo rotation through DLNA.
- Added a TV-browser slideshow page with previous/next/pause/stop controls, progress, clock, repeat and shuffle behavior.
- Added selectable Ambient display styles.
- Added Smart Photo Collages with side-by-side, asymmetric, 2×2, 3×2, featured and automatic layouts.
- Render collages to temporary JPEG files without modifying the original photographs.
- Added unit tests for collage layout planning.
- Added extended recognition for common video containers when providers return generic MIME types.


## 0.26.0

- Added a Settings screen with saved System, Light and Dark appearance modes.
- Added the current gallery permission state and a shortcut to Android app-permission settings.
- Added the installed app version and a short explanation of local direct playback.
- Added unit tests for appearance selection and unknown preference fallback.
- Return `416 Range Not Satisfiable` for byte-range requests against known empty media.
- Add unit coverage for byte-range response decisions when resource size is known or unknown.
- Test exact stream copies, bounded ranges, providers with no-op skip or zero-byte reads, and early source termination.

