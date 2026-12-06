package com.example

import com.example.data.engine.SignatureBiometricEngine
import com.example.data.model.VerificationVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

class SignatureBiometricEngineTest {

    private val engine = SignatureBiometricEngine()

    @Test
    fun genuinePairFromSameOwner_returnsHighSimilarityAndNotForged() {
        val ref = drawGenuineSignature(width = 400, height = 220, offsetX = 0f, offsetY = 0f, scale = 1f, naturalShift = 0f)
        val sample = drawGenuineSignature(width = 400, height = 220, offsetX = 0f, offsetY = 0f, scale = 1f, naturalShift = 2.5f)

        val output = engine.compareArgbBuffers(
            samplePixels = sample,
            sampleW = 400,
            sampleH = 220,
            refPixels = ref,
            refW = 400,
            refH = 220,
            thresholdPercent = 68
        )

        assertTrue("Gambar terbaca harus true", output.biometrics.isReadable)
        assertEquals(VerificationVerdict.ASLI, output.verdict)
        assertTrue("Skor kemiripan harus >= 68%, aktual=${output.biometrics.overallScore}", output.biometrics.overallScore >= 68f)
        assertTrue("Kemiripan struktur harus tinggi", output.biometrics.structuralSimilarity >= 65f)
        assertTrue("Kesamaan arah goresan harus tinggi", output.biometrics.strokeDirectionSimilarity >= 65f)
        assertTrue("Kesamaan proporsi harus tinggi", output.biometrics.aspectProportionMatch >= 75f)

        val matchGreen = 0xFF10B981.toInt()
        assertTrue("Peta diff harus memiliki piksel cocok hijau", output.diffPixels.any { it == matchGreen })
    }

    @Test
    fun genuineVsForgedSignature_returnsSignificantlyLowerScoreAndDifferentVerdict() {
        val ref = drawGenuineSignature(width = 400, height = 220, offsetX = 0f, offsetY = 0f, scale = 1f, naturalShift = 0f)
        val genuineSample = drawGenuineSignature(width = 400, height = 220, offsetX = 0f, offsetY = 0f, scale = 1f, naturalShift = 2.5f)
        val forgedSample = drawForgedSignature(width = 400, height = 220)

        val genuineOutput = engine.compareArgbBuffers(
            samplePixels = genuineSample,
            sampleW = 400,
            sampleH = 220,
            refPixels = ref,
            refW = 400,
            refH = 220,
            thresholdPercent = 68
        )
        val forgedOutput = engine.compareArgbBuffers(
            samplePixels = forgedSample,
            sampleW = 400,
            sampleH = 220,
            refPixels = ref,
            refW = 400,
            refH = 220,
            thresholdPercent = 68
        )

        assertTrue(forgedOutput.biometrics.isReadable)
        assertNotEquals(VerificationVerdict.ASLI, forgedOutput.verdict)
        assertTrue(
            "Skor pemalsuan (${forgedOutput.biometrics.overallScore}) harus jauh lebih rendah dari pasangan asli (${genuineOutput.biometrics.overallScore})",
            forgedOutput.biometrics.overallScore < genuineOutput.biometrics.overallScore - 15f
        )

        val diffRed = 0xFFEF4444.toInt()
        assertTrue("Peta diff harus menampilkan goresan berbeda berwarna merah", forgedOutput.diffPixels.any { it == diffRed })
    }

    @Test
    fun shiftedPositionAndDifferentPaperBackground_remainsMatch() {
        // Reference placed top-left on bright white paper
        val ref = drawGenuineSignature(
            width = 460,
            height = 280,
            offsetX = -55f,
            offsetY = -35f,
            scale = 0.78f,
            naturalShift = 0f,
            unevenShadowBg = false
        )
        // Sample placed bottom-right with shaded/tinted paper background
        val shiftedSample = drawGenuineSignature(
            width = 460,
            height = 280,
            offsetX = 55f,
            offsetY = 35f,
            scale = 0.78f,
            naturalShift = 1.5f,
            unevenShadowBg = true
        )

        val output = engine.compareArgbBuffers(
            samplePixels = shiftedSample,
            sampleW = 460,
            sampleH = 280,
            refPixels = ref,
            refW = 460,
            refH = 280,
            thresholdPercent = 68
        )

        assertTrue(output.biometrics.isReadable)
        assertEquals(
            "Pergeseran posisi & perbedaan latar tidak boleh dianggap tanda tangan berbeda (skor=${output.biometrics.overallScore})",
            VerificationVerdict.ASLI,
            output.verdict
        )
        assertTrue("Skor kemiripan posisi bergeser harus >= 75%", output.biometrics.overallScore >= 75f)
    }

    @Test
    fun differentImageSizesAndScales_preservesShapeAndMatches() {
        val smallRef = drawGenuineSignature(width = 240, height = 140, offsetX = 0f, offsetY = 0f, scale = 0.58f, naturalShift = 0f)
        val largeSample = drawGenuineSignature(width = 560, height = 320, offsetX = 0f, offsetY = 0f, scale = 1.35f, naturalShift = 1.0f)

        val output = engine.compareArgbBuffers(
            samplePixels = largeSample,
            sampleW = 560,
            sampleH = 320,
            refPixels = smallRef,
            refW = 240,
            refH = 140,
            thresholdPercent = 68
        )

        assertTrue(output.biometrics.isReadable)
        assertEquals(
            "Perbedaan ukuran/skala gambar dengan bentuk sama harus tetap cocok (skor=${output.biometrics.overallScore})",
            VerificationVerdict.ASLI,
            output.verdict
        )
        assertTrue("Skor skala berbeda harus >= 72%", output.biometrics.overallScore >= 72f)
    }

    @Test
    fun blankOrUnreadableImages_handledCleanlyWithoutFakeHighScore() {
        val validRef = drawGenuineSignature(width = 320, height = 180, offsetX = 0f, offsetY = 0f, scale = 0.8f, naturalShift = 0f)
        val blankWhite = IntArray(320 * 180) { 0xFFFFFFFF.toInt() }
        val solidDark = IntArray(320 * 180) { 0xFF151515.toInt() }

        val blankOutput = engine.compareArgbBuffers(
            samplePixels = blankWhite,
            sampleW = 320,
            sampleH = 180,
            refPixels = validRef,
            refW = 320,
            refH = 180,
            thresholdPercent = 68
        )
        val darkOutput = engine.compareArgbBuffers(
            samplePixels = solidDark,
            sampleW = 320,
            sampleH = 180,
            refPixels = validRef,
            refW = 320,
            refH = 180,
            thresholdPercent = 68
        )

        assertFalse("Gambar kosong harus ditandai tidak terbaca", blankOutput.biometrics.isReadable)
        assertEquals(VerificationVerdict.MENCURIGAKAN, blankOutput.verdict)
        assertEquals(0f, blankOutput.biometrics.overallScore, 0.01f)
        assertTrue(blankOutput.biometrics.qualityNote.isNotBlank())

        assertFalse("Gambar gelap polos harus ditandai tidak terbaca", darkOutput.biometrics.isReadable)
        assertEquals(VerificationVerdict.MENCURIGAKAN, darkOutput.verdict)
        assertEquals(0f, darkOutput.biometrics.overallScore, 0.01f)
        assertTrue(darkOutput.biometrics.qualityNote.isNotBlank())
    }

    @Test
    fun identicalImages_yieldHighPairwiseScoresAcrossAllSixMetrics() {
        val img = drawGenuineSignature(width = 400, height = 220, offsetX = 0f, offsetY = 0f, scale = 1f, naturalShift = 0f)
        val output = engine.compareArgbBuffers(
            samplePixels = img,
            sampleW = 400,
            sampleH = 220,
            refPixels = img.copyOf(),
            refW = 400,
            refH = 220,
            thresholdPercent = 68
        )

        val bio = output.biometrics
        assertTrue(bio.isReadable)
        assertEquals(VerificationVerdict.ASLI, output.verdict)
        assertTrue("overall=${bio.overallScore}", bio.overallScore >= 95f)
        assertTrue("structure=${bio.structuralSimilarity}", bio.structuralSimilarity >= 95f)
        assertTrue("direction=${bio.strokeDirectionSimilarity}", bio.strokeDirectionSimilarity >= 95f)
        assertTrue("aspect=${bio.aspectProportionMatch}", bio.aspectProportionMatch >= 95f)
        assertTrue("density=${bio.pixelDensityConsistency}", bio.pixelDensityConsistency >= 95f)
        assertTrue("continuity=${bio.strokeContinuity}", bio.strokeContinuity >= 95f)
        assertTrue("slope=${bio.slopeSimilarity}", bio.slopeSimilarity >= 95f)
        assertEquals(0f, bio.slopeDifferenceDeg, 0.1f)
    }

    // --- Pure JVM Raster Drawing Helpers ---

    private fun drawGenuineSignature(
        width: Int,
        height: Int,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        naturalShift: Float,
        unevenShadowBg: Boolean = false
    ): IntArray {
        val pixels = createBackground(width, height, unevenShadowBg)
        val cx = width / 2f + offsetX
        val cy = height / 2f + offsetY
        val inkColor = 0xFF141E3C.toInt()
        val thickness = max(2, (3.2f * scale).roundToInt())

        // Loop 1 (flowing calligraphic curve)
        val points = mutableListOf<Pair<Float, Float>>()
        for (i in 0..80) {
            val t = i / 80f
            val x = -110f + t * 210f
            val wave = -36f * sin(t * PI * 3.0).toFloat() + (if (i % 7 == 0) naturalShift * 0.4f else 0f)
            val y = wave - 8f * t
            points.add(cx + x * scale to cy + (y + naturalShift * sin(t * 4.0).toFloat()) * scale)
        }
        drawPolyline(pixels, width, height, points, thickness, inkColor)

        // Underline flourish
        val underline = mutableListOf<Pair<Float, Float>>()
        for (i in 0..40) {
            val t = i / 40f
            val x = -90f + t * 205f
            val y = 34f + 8f * sin(t * PI).toFloat() - 10f * t
            underline.add(cx + x * scale to cy + (y + naturalShift * 0.5f) * scale)
        }
        drawPolyline(pixels, width, height, underline, max(2, thickness - 1), inkColor)

        return pixels
    }

    private fun drawForgedSignature(width: Int, height: Int): IntArray {
        val pixels = createBackground(width, height, unevenShadowBg = false)
        val cx = width / 2f
        val cy = height / 2f
        val inkColor = 0xFF141E3C.toInt()

        // Completely different tall/narrow blocky shape with diagonal cross-strokes
        val stroke1 = listOf(
            cx - 45f to cy + 70f,
            cx - 40f to cy - 72f,
            cx + 5f to cy - 68f,
            cx + 10f to cy + 65f,
            cx + 48f to cy - 65f
        )
        drawPolyline(pixels, width, height, stroke1, 5, inkColor)

        val crossBar = listOf(
            cx - 60f to cy - 15f,
            cx + 62f to cy + 25f
        )
        drawPolyline(pixels, width, height, crossBar, 5, inkColor)

        // Disjoint extra dots / jagged marks
        val jagged = listOf(
            cx - 30f to cy + 40f,
            cx - 10f to cy + 5f,
            cx + 25f to cy + 52f,
            cx + 42f to cy + 12f
        )
        drawPolyline(pixels, width, height, jagged, 4, inkColor)

        return pixels
    }

    private fun createBackground(width: Int, height: Int, unevenShadowBg: Boolean): IntArray {
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val gray = if (unevenShadowBg) {
                    // Simulate warm/shaded camera paper gradient (230 down to 165)
                    val fx = x.toFloat() / max(1, width - 1)
                    val fy = y.toFloat() / max(1, height - 1)
                    (228f - 48f * fx - 18f * fy).roundToInt().coerceIn(150, 245)
                } else {
                    250
                }
                pixels[y * width + x] = (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
            }
        }
        return pixels
    }

    private fun drawPolyline(
        pixels: IntArray,
        w: Int,
        h: Int,
        pts: List<Pair<Float, Float>>,
        radius: Int,
        color: Int
    ) {
        for (i in 0 until pts.size - 1) {
            drawSegment(
                pixels, w, h,
                pts[i].first, pts[i].second,
                pts[i + 1].first, pts[i + 1].second,
                radius, color
            )
        }
    }

    private fun drawSegment(
        pixels: IntArray,
        w: Int,
        h: Int,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        radius: Int,
        color: Int
    ) {
        val dx = x1 - x0
        val dy = y1 - y0
        val steps = max(1, max(abs(dx), abs(dy)).roundToInt() * 2)
        val rSq = radius * radius
        for (s in 0..steps) {
            val t = s.toFloat() / steps.toFloat()
            val px = (x0 + dx * t).roundToInt()
            val py = (y0 + dy * t).roundToInt()
            for (oy in -radius..radius) {
                val ny = py + oy
                if (ny !in 0 until h) continue
                for (ox in -radius..radius) {
                    if (ox * ox + oy * oy > rSq) continue
                    val nx = px + ox
                    if (nx in 0 until w) {
                        pixels[ny * w + nx] = color
                    }
                }
            }
        }
    }
}
