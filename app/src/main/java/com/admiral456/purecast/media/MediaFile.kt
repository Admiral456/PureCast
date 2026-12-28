package com.admiral456.purecast.media

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import android.provider.OpenableColumns
import android.provider.MediaStore

data class MediaFile(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long?,
    val dateModifiedMillis: Long? = null,
    val albumName: String? = null,
    val durationMillis: Long? = null,
    val width: Int? = null,
    val height: Int? = null
) {
    val isImage: Boolean get() = ImageFormatCatalog.isImageMimeType(mimeType)
    val isVideo: Boolean get() = mimeType.substringBefore(';').trim().startsWith("video/", ignoreCase = true)
    val isPlayableMedia: Boolean get() = isImage || isVideo

    companion object {
        fun fromUri(context: Context, uri: Uri): MediaFile? {
            val resolver = context.contentResolver
            var name = uri.lastPathSegment?.substringAfterLast('/') ?: "media"
            var size: Long? = null

            val basicCursor = runCatching {
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )
            }.getOrNull() ?: runCatching {
                // Some document providers reject SIZE in the projection but still expose a name.
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )
            }.getOrNull()
            runCatching {
                basicCursor?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIndex >= 0) name = cursor.getString(nameIndex) ?: name
                        if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
                    }
                }
            }

            var dateModifiedMillis: Long? = null
            var albumName: String? = null
            var durationMillis: Long? = null
            var width: Int? = null
            var height: Int? = null

            // MediaStore providers differ: video/document URIs may reject image-only
            // columns. Try the richest projection first, then progressively fall back.
            val metadataProjections = listOf(
                arrayOf(
                    MediaStore.MediaColumns.DATE_MODIFIED,
                    MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME,
                    MediaStore.MediaColumns.WIDTH,
                    MediaStore.MediaColumns.HEIGHT,
                    MediaStore.Video.VideoColumns.DURATION
                ),
                arrayOf(
                    MediaStore.MediaColumns.DATE_MODIFIED,
                    MediaStore.MediaColumns.WIDTH,
                    MediaStore.MediaColumns.HEIGHT,
                    MediaStore.Video.VideoColumns.DURATION
                ),
                arrayOf(
                    MediaStore.MediaColumns.DATE_MODIFIED,
                    MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME
                ),
                arrayOf(MediaStore.MediaColumns.DATE_MODIFIED)
            )
            val metadataCursor = metadataProjections.firstNotNullOfOrNull { projection ->
                runCatching { resolver.query(uri, projection, null, null, null) }.getOrNull()
            }
            runCatching {
                metadataCursor?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        fun longValue(column: String): Long? {
                            val index = cursor.getColumnIndex(column)
                            return if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else null
                        }

                        val modifiedSeconds = longValue(MediaStore.MediaColumns.DATE_MODIFIED)
                        if (modifiedSeconds != null && modifiedSeconds > 0L) {
                            dateModifiedMillis = modifiedSeconds * 1_000L
                        }
                        val albumIndex = cursor.getColumnIndex(MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME)
                        if (albumIndex >= 0 && !cursor.isNull(albumIndex)) {
                            albumName = cursor.getString(albumIndex)?.trim()?.takeIf { it.isNotEmpty() }
                        }
                        durationMillis = longValue(MediaStore.Video.VideoColumns.DURATION)
                            ?.takeIf { it > 0L }
                        width = longValue(MediaStore.MediaColumns.WIDTH)
                            ?.takeIf { it > 0L && it <= Int.MAX_VALUE }?.toInt()
                        height = longValue(MediaStore.MediaColumns.HEIGHT)
                            ?.takeIf { it > 0L && it <= Int.MAX_VALUE }?.toInt()
                    }
                }
            }

            val extension = name.substringAfterLast('.', "").lowercase()
            val providerMime = runCatching {
                resolver.getType(uri)?.substringBefore(';')?.trim()?.lowercase()
            }.getOrNull()
            val mimeFromExtension = ImageFormatCatalog.mimeTypeForExtension(extension)
                ?: VideoFormatCatalog.mimeTypeForExtension(extension)
                ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            val mimeType = when {
                mimeFromExtension != null -> mimeFromExtension
                providerMime.isNullOrBlank() -> "application/octet-stream"
                providerMime in setOf("application/octet-stream", "binary/octet-stream") ->
                    providerMime
                else -> providerMime
            }
            return MediaFile(
                uri = uri,
                displayName = name,
                mimeType = mimeType,
                sizeBytes = size,
                dateModifiedMillis = dateModifiedMillis,
                albumName = albumName,
                durationMillis = durationMillis,
                width = width,
                height = height
            )
        }
    }
}
