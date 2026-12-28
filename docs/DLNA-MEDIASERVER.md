# PureCast phone-side DLNA MediaServer

## Purpose

This feature makes the Android phone a UPnP AV MediaServer (DMS). A compatible TV acts as the DLNA control point/Digital Media Player (DMP): it discovers PureCast, browses the ContentDirectory, and pulls the selected original media resource from the phone.

This complements rather than replaces:
- the existing push-based MediaRenderer path (phone sends SetAVTransportURI/Play);
- the LG webOS browser fallback;
- the app's local HTTP media server used for single-item push playback.

## Protocol surface

- SSDP multicast at 239.255.255.250:1900: NOTIFY alive/byebye and M-SEARCH replies for rootdevice, UDN, MediaServer:1, ContentDirectory:1 and ConnectionManager:1.
- UPnP device description at /dlna/device.xml.
- ContentDirectory SCPD and Browse/GetSystemUpdateID/GetSearchCapabilities/GetSortCapabilities, including initial GENA event notifications for local UPnP subscriptions.
- ConnectionManager SCPD and GetProtocolInfo/GetCurrentConnectionIDs/GetCurrentConnectionInfo; a default connection ID of 0 is reported because PrepareForConnection is not implemented.
- Browse tree: root -> Fotografie and Videa -> media items.
- UPnP GENA initial NOTIFY events for ContentDirectory and ConnectionManager subscriptions, with local-only callback validation, subscription renewal and sequence numbers.
- Original HTTP GET/HEAD resources with Accept-Ranges and single byte ranges; no transcoding.
- DIDL-Lite video resources include duration and resolution metadata when the Android media provider exposes it; the original resource byte stream remains unchanged.
- The in-app diagnostic records the exact video MIME type, source byte size, dimensions and duration advertised to the TV.
- Client disconnects and provider read errors are contained to the client worker; they are recorded in the in-app DLNA diagnostics instead of escaping the worker thread and crashing the app.
- Diagnostics report source metadata size, AssetFileDescriptor length/offset, requested byte range and actual bytes delivered.
- The active library snapshot contains up to 150 playable files already loaded into PureCast.

## User flow

Load the intended media in the gallery, open the Televize tab and start “Spustit DLNA MediaServer”. The LG UJ7507's Device Connector can then use Smartphone -> Content Share -> Wired LAN/Wi-Fi to browse a phone-side server. Stop sharing to remove the SSDP advertisement and close the HTTP server.

## Security and privacy

No cloud service is used. The HTTP resource URLs contain a random per-session token, but the DLNA server is intentionally discoverable and browseable by devices on the same local network while enabled. Use a trusted private network and stop sharing after use. This is LAN HTTP, not end-to-end encrypted transport.

## Verification

Pure unit tests cover DIDL-Lite catalog generation, metadata escaping, paging, resource URLs, protocolInfo MIME advertisement, SSDP target matching, GENA callback validation/initial event payloads and ConnectionManager state values. Android CI should compile the app, run unit tests, and package the APK. A successful CI run only verifies the implementation and packaging; physical LG / other TV discovery, folder browsing and real media decoding must still be verified on hardware.


## Crash diagnostics

- The app installs a process-wide uncaught-exception handler and writes the last Java/Kotlin crash stack to app-private storage before the default Android handler terminates the process.
- The in-app `Zkopírovat diagnostiku DLNA` action appends that report to the DLNA request log. The report is stored locally and copied only when the user explicitly requests it.
- Kernel kills / low-memory kills that do not produce a Java/Kotlin uncaught exception may not create a report; in that case Android bug report / Logcat is still required.


## TV-compatible video copies

- A video can be exported on the phone as a separate TV copy without changing the original source.
- The 4K preset requests HEVC video, AAC audio, a maximum average frame rate around 60 fps, and a hardware-encoder target bitrate up to 35 Mb/s at 3840x2160.
- Media3 Transformer uses Android MediaCodec hardware decoding/encoding. The export is written to a temporary file and then published in `Movies/PureCast` on Android 10+, or app-private storage on older Android versions.
- The preset does not silently downscale if the device cannot encode the requested 4K output. Hardware/decoder limitations are shown as an export error instead.
- The original file is never overwritten. The TV copy contains ordinary video/audio tracks; auxiliary camera metadata tracks are not copied as separate data tracks.
- A 4K 51-second export at the 35 Mb/s target is expected to be roughly 225 MB, but the actual size depends on the hardware encoder and scene complexity.
