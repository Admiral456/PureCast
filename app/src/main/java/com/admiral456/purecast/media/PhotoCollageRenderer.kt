package com.admiral456.purecast.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Builds a TV-friendly collage as a separate temporary image.
 * The source URIs are opened read-only and are never modified.
 */
object PhotoCollageRenderer {
    private const val OUTPUT_WIDTH = 2_560
    private const val OUTPUT_HEIGHT = 1_440
    private const val CELL_GAP = 18f
    private const val CORNER_RADIUS = 24f
    private const val JPEG_QUALITY = 95

    suspend fun create(
        context: Context,
        photos: List<MediaFile>,
        layout: PhotoCollageLayout
    ): MediaFile = withContext(Dispatchers.IO) {
        require(photos.all { it.isImage }) { "Koláž může obsahovat pouze fotografie." }
        val chosenPhotos = photos.take(layout.maxPhotos)
        require(chosenPhotos.size >= layout.minPhotos) {
            "Pro vybrané rozložení není dost fotografií."
        }
        val cells = PhotoCollageLayoutPlanner.plan(layout, chosenPhotos.size)
        val output = Bitmap.createBitmap(OUTPUT_WIDTH, OUTPUT_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.rgb(12, 17, 29))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        var outputFile: File? = null

        try {
            chosenPhotos.forEachIndexed { index, photo ->
                val cell = cells[index]
                val destination = RectF(
                    cell.left * OUTPUT_WIDTH + CELL_GAP / 2f,
                    cell.top * OUTPUT_HEIGHT + CELL_GAP / 2f,
                    cell.right * OUTPUT_WIDTH - CELL_GAP / 2f,
                    cell.bottom * OUTPUT_HEIGHT - CELL_GAP / 2f
                )
                require(destination.width() > 0f && destination.height() > 0f) {
                    "Rozložení koláže vytvořilo neplatnou oblast."
                }

                val bitmap = decodeForTarget(
                    context,
                    photo.uri,
                    destination.width().toInt().coerceAtLeast(1),
                    destination.height().toInt().coerceAtLeast(1)
                )
                try {
                    val clip = Path().apply {
                        addRoundRect(destination, CORNER_RADIUS, CORNER_RADIUS, Path.Direction.CW)
                    }
                    canvas.save()
                    canvas.clipPath(clip)
                    canvas.drawBitmap(bitmap, centerCropSource(bitmap, destination), destination, paint)
                    canvas.restore()
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }

            outputFile = File.createTempFile("purecast-collage-", ".jpg", context.cacheDir)
            FileOutputStream(outputFile).use { stream ->
                check(output.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)) {
                    "Koláž se nepodařilo uložit do JPEG."
                }
                stream.flush()
            }

            MediaFile(
                uri = Uri.fromFile(outputFile),
                displayName = "PureCast koláž.jpg",
                mimeType = "image/jpeg",
                sizeBytes = outputFile.length()
            )
        } catch (error: Exception) {
            outputFile?.delete()
            throw error
        } finally {
            if (!output.isRecycled) output.recycle()
        }
    }

    private fun decodeForTarget(
        context: Context,
        uri: Uri,
        targetWidth: Int,
        targetHeight: Int
    ): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)
                    decoder.setTargetSampleSize(
                        sampleSize(info.size.width, info.size.height, targetWidth, targetHeight)
                    )
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: throw IllegalStateException("Android nedokázal otevřít fotografii pro koláž.")

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalStateException("Android nedokázal zjistit rozměry fotografie.")
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, targetWidth, targetHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inDither = false
        }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: throw IllegalStateException("Fotografii se nepodařilo dekódovat pro koláž.")
    }

    internal fun sampleSize(width: Int, height: Int, targetWidth: Int, targetHeight: Int): Int {
        if (width <= 0 || height <= 0 || targetWidth <= 0 || targetHeight <= 0) return 1
        // Decode enough pixels for the crop, not merely for the uncropped source bounds.
        // Using max() undersamples wide/tall photos before center-cropping and makes
        // the resulting collage visibly soft. The smaller ratio is the limiting axis.
        val factor = minOf(
            width.toFloat() / targetWidth,
            height.toFloat() / targetHeight
        ).toInt().coerceAtLeast(1)
        return Integer.highestOneBit(factor).coerceAtLeast(1)
    }

    private fun centerCropSource(bitmap: Bitmap, destination: RectF): Rect {
        val sourceRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
        val destinationRatio = destination.width() / destination.height()
        return if (sourceRatio > destinationRatio) {
            val cropWidth = (bitmap.height * destinationRatio).toInt().coerceIn(1, bitmap.width)
            val left = (bitmap.width - cropWidth) / 2
            Rect(left, 0, left + cropWidth, bitmap.height)
        } else {
            val cropHeight = (bitmap.width / destinationRatio).toInt().coerceIn(1, bitmap.height)
            val top = (bitmap.height - cropHeight) / 2
            Rect(0, top, bitmap.width, top + cropHeight)
        }
    }
}
