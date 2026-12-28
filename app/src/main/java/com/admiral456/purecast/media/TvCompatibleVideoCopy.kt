package com.admiral456.purecast.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem as TransformerMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Creates an additional, locally transcoded copy for older TV decoders.
 *
 * The original MediaFile is never changed. The export decodes and re-encodes
 * video with the phone's hardware MediaCodec pipeline, drops frames above 60 fps,
 * keeps the original resolution, and writes a normal MP4 with HEVC/AAC tracks.
 */
@OptIn(UnstableApi::class)
object TvCompatibleVideoCopy {
    const val TARGET_FRAME_RATE = 60
    const val TARGET_4K_BITRATE_BITS_PER_SECOND = 35_000_000
    private const val MIN_VIDEO_BITRATE_BITS_PER_SECOND = 5_000_000
    private const val BUFFER_SIZE = 64 * 1024
    private const val DISK_RESERVE_BYTES = 64L * 1024L * 1024L

    suspend fun create(
        context: Context,
        source: MediaFile,
        onProgress: (Int) -> Unit = {}
    ): MediaFile {
        require(source.isVideo) { "Kompatibilní kopii lze vytvořit pouze z videa." }

        val appContext = context.applicationContext
        val technicalInfo = withContext(Dispatchers.IO) {
            MediaInspector.inspect(appContext, source)
        }
        val width = (source.width ?: technicalInfo?.width)?.takeIf { it > 0 }
        val height = (source.height ?: technicalInfo?.height)?.takeIf { it > 0 }
        val sourceBitrate = technicalInfo?.bitrateBitsPerSecond?.takeIf { it > 0L }
        val targetBitrate = targetBitrate(width, height, sourceBitrate)
        val durationMillis = source.durationMillis ?: technicalInfo?.durationMillis

        val tempDirectory = File(appContext.cacheDir, "tv-compatible-transcode")
        if (!tempDirectory.exists() && !tempDirectory.mkdirs()) {
            throw IllegalStateException("Nepodařilo se vytvořit dočasnou složku pro převod.")
        }
        // Remove abandoned partial exports from a previous interrupted attempt.
        tempDirectory.listFiles()?.filter { it.isFile && it.name.endsWith(".partial.mp4") }
            ?.forEach { runCatching { it.delete() } }

        val expectedBytes = durationMillis
            ?.takeIf { it > 0L }
            ?.let { it * targetBitrate / 8_000L }
            ?: 256L * 1024L * 1024L
        val requiredFreeBytes = expectedBytes * 2L + DISK_RESERVE_BYTES
        val availableBytes = StatFs(tempDirectory.absolutePath).availableBytes
        if (availableBytes < requiredFreeBytes) {
            throw IllegalStateException(
                "Pro bezpečný převod není dost volného místa. Potřebuji přibližně " +
                    "${formatBytes(requiredFreeBytes)}, volných je ${formatBytes(availableBytes)}."
            )
        }

        val baseName = source.displayName.substringBeforeLast('.', source.displayName)
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(72)
            .ifBlank { "video" }
        val tempFile = File(
            tempDirectory,
            "$baseName-TV-4K60-${System.currentTimeMillis()}.partial.mp4"
        )

        try {
            export(
                context = appContext,
                source = source,
                output = tempFile,
                targetBitrate = targetBitrate,
                onProgress = onProgress
            )
            if (!tempFile.isFile || tempFile.length() <= 0L) {
                throw IllegalStateException("Převod skončil bez platného výstupního souboru.")
            }

            val publishedUri = withContext(Dispatchers.IO) {
                publishCopy(appContext, tempFile, baseName)
            }
            return MediaFile.fromUri(appContext, publishedUri)
                ?: MediaFile(
                    uri = publishedUri,
                    displayName = publishedUri.lastPathSegment?.substringAfterLast('/') ?: "$baseName-TV-4K60.mp4",
                    mimeType = "video/mp4",
                    sizeBytes = tempFile.length(),
                    durationMillis = durationMillis,
                    width = width,
                    height = height
                )
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private suspend fun export(
        context: Context,
        source: MediaFile,
        output: File,
        targetBitrate: Int,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine<Unit> { continuation ->
            val handler = Handler(Looper.getMainLooper())
            val progressHolder = ProgressHolder()
            var transformer: Transformer? = null

            val progressRunnable = object : Runnable {
                override fun run() {
                    val activeTransformer = transformer ?: return
                    if (!continuation.isActive) return
                    val state = runCatching {
                        activeTransformer.getProgress(progressHolder)
                    }.getOrNull()
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        runCatching { onProgress(progressHolder.progress.coerceIn(0, 100)) }
                    }
                    if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                        handler.postDelayed(this, 500L)
                    }
                }
            }

            val listener = object : Transformer.Listener {
                override fun onCompleted(
                    composition: androidx.media3.transformer.Composition,
                    exportResult: ExportResult
                ) {
                    handler.removeCallbacks(progressRunnable)
                    if (continuation.isActive) {
                        runCatching { onProgress(100) }
                        continuation.resume(Unit)
                    }
                }

                override fun onError(
                    composition: androidx.media3.transformer.Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    handler.removeCallbacks(progressRunnable)
                    if (continuation.isActive) {
                        continuation.resumeWithException(
                            IllegalStateException(
                                "Převod videa selhal: ${exportException.message ?: exportException.errorCodeName}",
                                exportException
                            )
                        )
                    }
                }
            }

            try {
                output.delete()
                val encoderFactory = DefaultEncoderFactory.Builder(context)
                    // Never silently downscale if this phone cannot encode the requested 4K format.
                    .setEnableFallback(false)
                    .setRequestedVideoEncoderSettings(
                        VideoEncoderSettings.Builder()
                            .setBitrate(targetBitrate)
                            .setiFrameIntervalSeconds(2f)
                            .build()
                    )
                    .build()

                val effects = Effects(
                    emptyList(),
                    listOf(FrameDropEffect.createDefaultFrameDropEffect(TARGET_FRAME_RATE.toFloat()))
                )
                val editedItem = EditedMediaItem.Builder(
                    TransformerMediaItem.fromUri(source.uri)
                ).setEffects(effects).build()

                transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H265)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(encoderFactory)
                    .addListener(listener)
                    .build()

                continuation.invokeOnCancellation {
                    handler.removeCallbacks(progressRunnable)
                    handler.post { runCatching { transformer?.cancel() } }
                }
                transformer?.start(editedItem, output.absolutePath)
                handler.post(progressRunnable)
            } catch (error: Exception) {
                handler.removeCallbacks(progressRunnable)
                if (continuation.isActive) continuation.resumeWithException(error)
            }
        }
    }

    private fun publishCopy(context: Context, tempFile: File, baseName: String): Uri {
        val displayName = "$baseName-TV-4K60-${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/PureCast"
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Android nedovolil uložit kompatibilní kopii do složky Movies/PureCast.")
            try {
                resolver.openOutputStream(uri, "w")?.buffered()?.use { output ->
                    tempFile.inputStream().buffered().use { input ->
                        input.copyTo(output, BUFFER_SIZE)
                    }
                } ?: throw IllegalStateException("Nelze otevřít cílový videosoubor.")
                val publishValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, publishValues, null, null)
                return uri
            } catch (error: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw error
            }
        }

        val directory = File(context.filesDir, "tv-compatible")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("Nepodařilo se vytvořit složku kompatibilních videí.")
        }
        val destination = File(directory, displayName)
        tempFile.inputStream().buffered().use { input ->
            destination.outputStream().buffered().use { output ->
                input.copyTo(output, BUFFER_SIZE)
            }
        }
        return try {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.updates",
                destination
            )
        } catch (error: Exception) {
            destination.delete()
            throw error
        }
    }

    internal fun targetBitrate(
        width: Int?,
        height: Int?,
        sourceBitrate: Long? = null
    ): Int {
        val pixels = if ((width ?: 0) > 0 && (height ?: 0) > 0) {
            width!!.toLong() * height!!.toLong()
        } else {
            3840L * 2160L
        }
        val resolutionScale = pixels.toDouble() / (3840.0 * 2160.0)
        val resolutionTarget = (TARGET_4K_BITRATE_BITS_PER_SECOND * resolutionScale)
            .toLong()
            .coerceIn(MIN_VIDEO_BITRATE_BITS_PER_SECOND.toLong(), TARGET_4K_BITRATE_BITS_PER_SECOND.toLong())
        val sourceLimit = sourceBitrate
            ?.takeIf { it > 0L }
            ?.coerceAtMost(Int.MAX_VALUE.toLong())
        return minOf(
            resolutionTarget,
            sourceLimit ?: resolutionTarget
        ).toInt().coerceAtLeast(MIN_VIDEO_BITRATE_BITS_PER_SECOND)
    }

    private fun formatBytes(bytes: Long): String {
        val mebibytes = bytes / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.0f MiB", mebibytes)
    }
}
