package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint

object ImageProcessorUtil {

    /**
     * Rotates bitmap by given angle (e.g. 90, 180, 270)
     */
    fun rotateBitmap(bitmap: Bitmap, degrees: Float): Bitmap {
        if (degrees % 360f == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /**
     * Crops bitmap within relative bounding box (0.0f - 1.0f)
     */
    fun cropBitmap(
        bitmap: Bitmap,
        leftRatio: Float,
        topRatio: Float,
        rightRatio: Float,
        bottomRatio: Float
    ): Bitmap {
        val width = bitmap.width
        val height = bitmap.height

        val x = (leftRatio.coerceIn(0f, 1f) * width).toInt().coerceIn(0, width - 1)
        val y = (topRatio.coerceIn(0f, 1f) * height).toInt().coerceIn(0, height - 1)
        val w = ((rightRatio.coerceIn(0f, 1f) * width).toInt() - x).coerceIn(1, width - x)
        val h = ((bottomRatio.coerceIn(0f, 1f) * height).toInt() - y).coerceIn(1, height - y)

        return Bitmap.createBitmap(bitmap, x, y, w, h)
    }

    /**
     * Auto Clean & B/W Enhance:
     * Removes shadows, background noise, and makes ink strokes crisp and bold.
     */
    fun autoCleanAndEnhance(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        // Calculate average grayscale brightness
        var totalLum = 0L
        for (pixel in pixels) {
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val lum = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
            totalLum += lum
        }
        val avgLum = (totalLum / pixels.size).coerceIn(100L, 220L).toInt()
        val threshold = (avgLum * 0.88).toInt() // Ink is significantly darker than average paper

        for (i in pixels.indices) {
            val pixel = pixels[i]
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val lum = (0.299 * r + 0.587 * g + 0.114 * b).toInt()

            if (lum < threshold) {
                // Ink stroke: Make deep crisp black/dark slate
                val factor = (lum.toFloat() / threshold).coerceIn(0f, 1f)
                val inkVal = (factor * 30).toInt()
                pixels[i] = Color.rgb(inkVal, inkVal, inkVal)
            } else {
                // Background paper: make pure clean white
                pixels[i] = Color.WHITE
            }
        }

        output.setPixels(pixels, 0, width, 0, 0, width, height)
        return output
    }

    /**
     * Converts a signature on white paper into a transparent PNG (alpha background)
     * so it can be pasted onto documents seamlessly!
     */
    fun makeTransparentSignature(bitmap: Bitmap, inkColor: Int = Color.parseColor("#1E3A8A")): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val targetR = (inkColor shr 16) and 0xFF
        val targetG = (inkColor shr 8) and 0xFF
        val targetB = inkColor and 0xFF

        for (i in pixels.indices) {
            val pixel = pixels[i]
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val lum = (0.299 * r + 0.587 * g + 0.114 * b).toInt()

            // If it's ink (dark), make it opaque; if it's paper (bright), make it transparent
            val alpha = (255 - lum).coerceIn(0, 255)
            if (alpha > 40) {
                pixels[i] = Color.argb(alpha, targetR, targetG, targetB)
            } else {
                pixels[i] = Color.TRANSPARENT
            }
        }

        output.setPixels(pixels, 0, width, 0, 0, width, height)
        return output
    }
}
