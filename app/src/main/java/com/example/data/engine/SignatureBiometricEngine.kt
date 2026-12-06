package com.example.data.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.model.SignatureBiometrics
import com.example.data.model.VerificationVerdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class SignatureBiometricEngine {

    internal data class ComparisonOutput(
        val verdict: VerificationVerdict,
        val biometrics: SignatureBiometrics,
        val diffPixels: IntArray,
        val diffSize: Int
    )

    internal data class ProcessedSignature(
        val width: Int,
        val height: Int,
        val alignedInk: BooleanArray,
        val alignedIntensity: FloatArray,
        val rawBoxWidth: Int,
        val rawBoxHeight: Int,
        val rawInkCount: Int,
        val inkDensity: Float,
        val avgStrokeWidth: Float,
        val slopeDegrees: Float,
        val continuityScore: Float,
        val smoothnessScore: Float,
        val normCentroidX: Float,
        val normCentroidY: Float,
        val isReadable: Boolean,
        val qualityIssue: String = ""
    )

    suspend fun analyzeSingle(bitmap: Bitmap): Pair<VerificationVerdict, SignatureBiometrics> =
        withContext(Dispatchers.Default) {
            val w = bitmap.width
            val h = bitmap.height
            if (bitmap.isRecycled || w <= 0 || h <= 0) {
                return@withContext Pair(
                    VerificationVerdict.MENCURIGAKAN,
                    SignatureBiometrics(
                        isReadable = false,
                        qualityNote = "Gambar tanda tangan kosong atau tidak valid."
                    )
                )
            }
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            val proc = preprocessArgbBuffer(pixels, w, h)
            if (!proc.isReadable) {
                return@withContext Pair(
                    VerificationVerdict.MENCURIGAKAN,
                    SignatureBiometrics(
                        isReadable = false,
                        qualityNote = proc.qualityIssue
                    )
                )
            }

            val aspect = proc.rawBoxWidth.toFloat() / max(1f, proc.rawBoxHeight.toFloat())
            val aspectScore = (100f - abs(aspect - 2.2f) * 14f).coerceIn(30f, 96f)
            val combinedScore = (
                proc.continuityScore * 0.35f +
                    proc.smoothnessScore * 0.35f +
                    (proc.inkDensity * 3.5f).coerceIn(20f, 95f) * 0.15f +
                    aspectScore * 0.15f
                ).coerceIn(0f, 100f)

            val verdict = when {
                combinedScore >= 70f -> VerificationVerdict.ASLI
                combinedScore <= 50f -> VerificationVerdict.PALSU
                else -> VerificationVerdict.MENCURIGAKAN
            }

            val biometrics = SignatureBiometrics(
                strokeContinuity = round1(proc.continuityScore),
                aspectProportionMatch = round1(aspectScore),
                pixelDensityConsistency = round1((proc.inkDensity * 3.5f).coerceIn(20f, 95f)),
                baselineSlope = round1(proc.slopeDegrees),
                structuralSimilarity = round1(combinedScore),
                smoothnessScore = round1(proc.smoothnessScore),
                overallScore = round1(combinedScore),
                strokeDirectionSimilarity = round1(proc.smoothnessScore),
                slopeSimilarity = 100f,
                slopeDifferenceDeg = 0f,
                isReadable = true
            )

            Pair(verdict, biometrics)
        }

    suspend fun compareSignatures(
        sampleBitmap: Bitmap,
        referenceBitmap: Bitmap,
        thresholdPercent: Int = 70
    ): Triple<VerificationVerdict, SignatureBiometrics, Bitmap> = withContext(Dispatchers.Default) {
        val sampleValid = !sampleBitmap.isRecycled && sampleBitmap.width > 0 && sampleBitmap.height > 0
        val refValid = !referenceBitmap.isRecycled && referenceBitmap.width > 0 && referenceBitmap.height > 0

        if (!sampleValid || !refValid) {
            val emptyDiff = Bitmap.createBitmap(CANONICAL_SIZE, CANONICAL_SIZE, Bitmap.Config.ARGB_8888)
            emptyDiff.eraseColor(Color.WHITE)
            return@withContext Triple(
                VerificationVerdict.MENCURIGAKAN,
                SignatureBiometrics(
                    isReadable = false,
                    qualityNote = "Salah satu gambar tanda tangan kosong atau rusak."
                ),
                emptyDiff
            )
        }

        val samplePixels = IntArray(sampleBitmap.width * sampleBitmap.height)
        sampleBitmap.getPixels(samplePixels, 0, sampleBitmap.width, 0, 0, sampleBitmap.width, sampleBitmap.height)

        val refPixels = IntArray(referenceBitmap.width * referenceBitmap.height)
        referenceBitmap.getPixels(refPixels, 0, referenceBitmap.width, 0, 0, referenceBitmap.width, referenceBitmap.height)

        val output = compareArgbBuffers(
            samplePixels = samplePixels,
            sampleW = sampleBitmap.width,
            sampleH = sampleBitmap.height,
            refPixels = refPixels,
            refW = referenceBitmap.width,
            refH = referenceBitmap.height,
            thresholdPercent = thresholdPercent
        )

        val diffBitmap = Bitmap.createBitmap(output.diffSize, output.diffSize, Bitmap.Config.ARGB_8888)
        diffBitmap.setPixels(output.diffPixels, 0, output.diffSize, 0, 0, output.diffSize, output.diffSize)

        Triple(output.verdict, output.biometrics, diffBitmap)
    }

    internal fun compareArgbBuffers(
        samplePixels: IntArray,
        sampleW: Int,
        sampleH: Int,
        refPixels: IntArray,
        refW: Int,
        refH: Int,
        thresholdPercent: Int = 70
    ): ComparisonOutput {
        val sampleProc = preprocessArgbBuffer(samplePixels, sampleW, sampleH)
        val refProc = preprocessArgbBuffer(refPixels, refW, refH)

        if (!sampleProc.isReadable || !refProc.isReadable) {
            val reason = when {
                !sampleProc.isReadable && !refProc.isReadable ->
                    "Kedua gambar tidak terbaca atau terlalu buram (${sampleProc.qualityIssue})."
                !sampleProc.isReadable ->
                    "Gambar sampel tidak terbaca: ${sampleProc.qualityIssue}"
                else ->
                    "Gambar pembanding tidak terbaca: ${refProc.qualityIssue}"
            }
            val blankDiff = IntArray(CANONICAL_SIZE * CANONICAL_SIZE) { 0xFFFFFFFF.toInt() }
            return ComparisonOutput(
                verdict = VerificationVerdict.MENCURIGAKAN,
                biometrics = SignatureBiometrics(
                    isReadable = false,
                    qualityNote = reason
                ),
                diffPixels = blankDiff,
                diffSize = CANONICAL_SIZE
            )
        }

        val n = CANONICAL_SIZE

        // Fine local translation alignment (handles slight centroid shift from long signature tails)
        val (shiftX, shiftY) = findBestTranslationShift(
            sample = sampleProc.alignedInk,
            ref = refProc.alignedInk,
            size = n
        )

        val shiftedSampleInk = shiftBooleanGrid(sampleProc.alignedInk, n, shiftX, shiftY)
        val shiftedSampleIntensity = shiftFloatGrid(sampleProc.alignedIntensity, n, shiftX, shiftY)

        // 1. Structural Shape Similarity (tolerant distance F1 + Chamfer distance + 8x8 spatial zone cosine)
        val softOverlap = computeTolerantOverlapScore(shiftedSampleInk, refProc.alignedInk, n, radius = 3)
        val chamferSim = computeChamferSimilarity(shiftedSampleInk, refProc.alignedInk, n)
        val zoneCosine = computeSpatialZoneCosine(shiftedSampleInk, refProc.alignedInk, n, gridDiv = 8)
        val structuralSimilarity = (
            softOverlap * 0.45f +
                chamferSim * 0.30f +
                zoneCosine * 0.25f
            ).coerceIn(0f, 100f)

        // 2. Stroke Pattern & Direction Similarity (8-bin gradient orientation histogram + X/Y projections)
        val globalOrientSim = computeOrientationHistogramSimilarity(
            shiftedSampleIntensity,
            refProc.alignedIntensity,
            n,
            subGrids = 1
        )
        val quadrantOrientSim = computeOrientationHistogramSimilarity(
            shiftedSampleIntensity,
            refProc.alignedIntensity,
            n,
            subGrids = 2
        )
        val profileSim = computeProjectionProfileSimilarity(shiftedSampleInk, refProc.alignedInk, n)
        val strokeDirectionSimilarity = (
            quadrantOrientSim * 0.50f +
                globalOrientSim * 0.25f +
                profileSim * 0.25f
            ).coerceIn(0f, 100f)

        // 3. Aspect Ratio & Geometric Proportion Match (compares BOTH raw aspect ratios + centroid balance)
        val sampleAspect = sampleProc.rawBoxWidth.toFloat() / max(1f, sampleProc.rawBoxHeight.toFloat())
        val refAspect = refProc.rawBoxWidth.toFloat() / max(1f, refProc.rawBoxHeight.toFloat())
        val rawAspectRatioSim = (min(sampleAspect, refAspect) / max(sampleAspect, refAspect)) * 100f
        val centroidDelta = abs(sampleProc.normCentroidX - refProc.normCentroidX) +
            abs(sampleProc.normCentroidY - refProc.normCentroidY)
        val centroidBalanceSim = (100f - centroidDelta * 110f).coerceIn(0f, 100f)
        val aspectProportionMatch = (rawAspectRatioSim * 0.72f + centroidBalanceSim * 0.28f).coerceIn(0f, 100f)

        // 4. Ink Density & Stroke Width Consistency (compares BOTH images)
        val densityRatio = if (max(sampleProc.inkDensity, refProc.inkDensity) > 0f) {
            (min(sampleProc.inkDensity, refProc.inkDensity) / max(sampleProc.inkDensity, refProc.inkDensity)) * 100f
        } else 0f
        val widthRatio = if (max(sampleProc.avgStrokeWidth, refProc.avgStrokeWidth) > 0f) {
            (min(sampleProc.avgStrokeWidth, refProc.avgStrokeWidth) / max(sampleProc.avgStrokeWidth, refProc.avgStrokeWidth)) * 100f
        } else 0f
        val pixelDensityConsistency = (densityRatio * 0.60f + widthRatio * 0.40f).coerceIn(0f, 100f)

        // 5. Stroke Continuity & Smoothness Comparison (compares BOTH images, never sample alone)
        val continuityRatio = if (max(sampleProc.continuityScore, refProc.continuityScore) > 0f) {
            (min(sampleProc.continuityScore, refProc.continuityScore) / max(sampleProc.continuityScore, refProc.continuityScore)) * 100f
        } else 0f
        val smoothnessDiff = abs(sampleProc.smoothnessScore - refProc.smoothnessScore)
        val smoothnessSim = (100f - smoothnessDiff * 1.15f).coerceIn(0f, 100f)
        val continuityComparison = (continuityRatio * 0.50f + smoothnessSim * 0.50f).coerceIn(0f, 100f)

        // 6. Signature Slope / Tilt Similarity (compares BOTH images)
        val slopeDiff = abs(sampleProc.slopeDegrees - refProc.slopeDegrees)
        val slopeSimilarity = (100f - slopeDiff * 2.8f).coerceIn(0f, 100f)

        // Weighted Overall Similarity Score (NOT "model accuracy")
        val overall = (
            structuralSimilarity * 0.36f +
                strokeDirectionSimilarity * 0.22f +
                aspectProportionMatch * 0.14f +
                pixelDensityConsistency * 0.10f +
                continuityComparison * 0.10f +
                slopeSimilarity * 0.08f
            ).coerceIn(0f, 100f)

        val verdict = when {
            overall >= thresholdPercent.toFloat() -> VerificationVerdict.ASLI
            overall <= (thresholdPercent - 20).toFloat() -> VerificationVerdict.PALSU
            else -> VerificationVerdict.MENCURIGAKAN
        }

        val diffPixels = buildDiffPixelBuffer(shiftedSampleInk, refProc.alignedInk, n)

        val biometrics = SignatureBiometrics(
            strokeContinuity = round1(continuityComparison),
            aspectProportionMatch = round1(aspectProportionMatch),
            pixelDensityConsistency = round1(pixelDensityConsistency),
            baselineSlope = round1(sampleProc.slopeDegrees),
            structuralSimilarity = round1(structuralSimilarity),
            smoothnessScore = round1(smoothnessSim),
            overallScore = round1(overall),
            strokeDirectionSimilarity = round1(strokeDirectionSimilarity),
            slopeSimilarity = round1(slopeSimilarity),
            slopeDifferenceDeg = round1(slopeDiff),
            isReadable = true,
            qualityNote = ""
        )

        return ComparisonOutput(
            verdict = verdict,
            biometrics = biometrics,
            diffPixels = diffPixels,
            diffSize = n
        )
    }

    internal fun preprocessArgbBuffer(pixels: IntArray, w: Int, h: Int): ProcessedSignature {
        if (w < 16 || h < 16 || pixels.size < w * h) {
            return unreadableResult(w, h, "Resolusi gambar terlalu kecil.")
        }

        // Downsample very large camera photos first while preserving aspect ratio for fast, clean processing
        val (workPixels, workW, workH) = downsampleIfNeeded(pixels, w, h, maxDim = 480)

        // 1. Grayscale conversion (transparent pixels -> white paper 255)
        val gray = IntArray(workW * workH)
        val hist = IntArray(256)
        for (i in 0 until workW * workH) {
            val px = workPixels[i]
            val alpha = (px ushr 24) and 0xFF
            val luma = if (alpha < 50) {
                255
            } else {
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                ((299 * r + 587 * g + 114 * b) / 1000).coerceIn(0, 255)
            }
            gray[i] = luma
            hist[luma]++
        }

        // Check global dynamic range (sparse signatures may cover < 10% of image, so use min..max)
        var minLuma = 255
        var maxLuma = 0
        for (i in 0..255) {
            if (hist[i] > 0) {
                if (i < minLuma) minLuma = i
                if (i > maxLuma) maxLuma = i
            }
        }
        if (maxLuma - minLuma < 18) {
            return unreadableResult(workW, workH, "Gambar kosong atau kontras terlalu rendah.")
        }

        // 2. Illumination / background normalization via coarse grid local p90 (handles shadows & tinted paper)
        val normGray = normalizeIllumination(gray, workW, workH)

        // 3. Otsu thresholding + contrast verification on normalized image
        val normHist = IntArray(256)
        var normMin = 255
        for (v in normGray) {
            normHist[v]++
            if (v < normMin) normMin = v
        }
        val bgLevel = percentileFromHist(normHist, normGray.size, 0.90f)
        if (bgLevel - normMin < 22) {
            return unreadableResult(workW, workH, "Kontras tanda tangan terhadap latar belakang terlalu rendah.")
        }
        val otsuThresh = computeOtsuThreshold(normHist, normGray.size)
        val effectiveThresh = min(otsuThresh, bgLevel - 20).coerceIn(30, 225)

        val binary = BooleanArray(workW * workH)
        var rawInk = 0
        for (i in normGray.indices) {
            if (normGray[i] < effectiveThresh) {
                binary[i] = true
                rawInk++
            }
        }

        if (rawInk < 12) {
            return unreadableResult(workW, workH, "Tidak ditemukan goresan tinta yang jelas.")
        }

        // 4. Noise reduction: remove isolated speckles & fill 1px pinholes
        val denoised = despeckleAndHeal(binary, workW, workH)

        // Remove tiny stray dust components (< 4 pixels) if larger components exist
        val cleaned = removeTinyComponents(denoised, workW, workH, minComponentSize = 4)

        var inkCount = 0
        var minX = workW
        var maxX = -1
        var minY = workH
        var maxY = -1
        for (y in 0 until workH) {
            val rowOffset = y * workW
            for (x in 0 until workW) {
                if (cleaned[rowOffset + x]) {
                    inkCount++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        val totalPixels = workW * workH
        if (inkCount < 16 || minX >= maxX || minY >= maxY) {
            return unreadableResult(workW, workH, "Goresan tanda tangan tidak cukup jelas setelah pembersihan noise.")
        }
        val inkCoverage = inkCount.toFloat() / totalPixels.toFloat()
        if (inkCoverage > 0.72f) {
            return unreadableResult(workW, workH, "Gambar terlalu gelap atau dipenuhi bayangan/blok hitam.")
        }

        // 5. Auto-crop whitespace around signature
        val boxW = maxX - minX + 1
        val boxH = maxY - minY + 1
        if (boxW < 8 || boxH < 8) {
            return unreadableResult(workW, workH, "Area tanda tangan terlalu kecil atau terpotong.")
        }

        // Compute ink statistics in cropped space
        var sumX = 0.0
        var sumY = 0.0
        var hTransitions = 0
        var vTransitions = 0
        var edgePixels = 0

        for (y in minY..maxY) {
            var prev = false
            val rowOffset = y * workW
            for (x in minX..maxX) {
                val isInk = cleaned[rowOffset + x]
                if (isInk) {
                    sumX += (x - minX)
                    sumY += (y - minY)
                    // Check 4-neighbor edge pixel for stroke width estimation
                    val up = y > 0 && cleaned[(y - 1) * workW + x]
                    val down = y < workH - 1 && cleaned[(y + 1) * workW + x]
                    val left = x > 0 && cleaned[rowOffset + x - 1]
                    val right = x < workW - 1 && cleaned[rowOffset + x + 1]
                    if (!up || !down || !left || !right) {
                        edgePixels++
                    }
                }
                if (isInk != prev) {
                    hTransitions++
                    prev = isInk
                }
            }
        }

        for (x in minX..maxX) {
            var prev = false
            for (y in minY..maxY) {
                val isInk = cleaned[y * workW + x]
                if (isInk != prev) {
                    vTransitions++
                    prev = isInk
                }
            }
        }

        val cx = sumX / inkCount
        val cy = sumY / inkCount
        val normCx = (cx / max(1, boxW - 1)).toFloat().coerceIn(0f, 1f)
        val normCy = (cy / max(1, boxH - 1)).toFloat().coerceIn(0f, 1f)

        // Principal orientation via central moments (captures overall slant/baseline tilt)
        var mu20 = 0.0
        var mu02 = 0.0
        var mu11 = 0.0
        for (y in minY..maxY) {
            val rowOffset = y * workW
            val dy = (y - minY) - cy
            for (x in minX..maxX) {
                if (cleaned[rowOffset + x]) {
                    val dx = (x - minX) - cx
                    mu20 += dx * dx
                    mu02 += dy * dy
                    mu11 += dx * dy
                }
            }
        }
        val rawAngleRad = 0.5 * atan2(2.0 * mu11, mu20 - mu02)
        val rawAngleDeg = (rawAngleRad * 180.0 / PI).toFloat()
        // Only treat principal axis as baseline tilt when shape is reasonably elongated
        val trace = mu20 + mu02
        val detTerm = sqrt((mu20 - mu02) * (mu20 - mu02) + 4.0 * mu11 * mu11)
        val lambda1 = (trace + detTerm) * 0.5
        val lambda2 = max(1e-6, (trace - detTerm) * 0.5)
        val elongation = lambda1 / lambda2
        val slopeDeg = if (elongation >= 1.6 && abs(rawAngleDeg) <= 40f) {
            rawAngleDeg
        } else {
            0f
        }

        // Continuity & Smoothness metrics on raw ink mask
        val componentCount = countConnectedComponents(cleaned, workW, workH, minX, maxX, minY, maxY)
        val avgStrokeWidth = (inkCount.toFloat() * 2f) / max(1f, edgePixels.toFloat())
        val fragmentationRatio = componentCount.toFloat() / max(1f, sqrt(inkCount.toFloat()) * 0.35f)
        val continuityScore = (100f - max(0f, fragmentationRatio - 1f) * 18f).coerceIn(15f, 99f)

        val normalizedTransitions = (hTransitions + vTransitions).toFloat() / max(1f, inkCount.toFloat())
        val smoothnessScore = (100f - normalizedTransitions * 58f).coerceIn(15f, 99f)

        val inkDensity = (inkCount.toFloat() / (boxW.toFloat() * boxH.toFloat())) * 100f

        // 6. Aspect-ratio-preserving & centroid-centered canonical normalization (with gentle de-tilt)
        val canonicalSize = CANONICAL_SIZE
        val activeSpan = canonicalSize - 24f // 12px margin around signature
        val scale = min(activeSpan / boxW.toFloat(), activeSpan / boxH.toFloat())
        val targetCenter = canonicalSize / 2f

        val correctionRad = if (abs(slopeDeg) in 2f..28f) {
            (-slopeDeg * PI / 180.0)
        } else {
            0.0
        }
        val cosA = cos(correctionRad)
        val sinA = sin(correctionRad)

        val alignedIntensity = FloatArray(canonicalSize * canonicalSize)
        val alignedInk = BooleanArray(canonicalSize * canonicalSize)

        for (ty in 0 until canonicalSize) {
            val dyT = (ty - targetCenter) / scale
            for (tx in 0 until canonicalSize) {
                val dxT = (tx - targetCenter) / scale
                // Inverse rotation around ink centroid
                val srcX = (dxT * cosA - dyT * sinA + cx + minX).roundToInt()
                val srcY = (dxT * sinA + dyT * cosA + cy + minY).roundToInt()
                if (srcX in minX..maxX && srcY in minY..maxY) {
                    val srcIdx = srcY * workW + srcX
                    if (cleaned[srcIdx]) {
                        val dstIdx = ty * canonicalSize + tx
                        alignedInk[dstIdx] = true
                        val darkness = ((effectiveThresh - normGray[srcIdx]).toFloat() / max(1f, effectiveThresh.toFloat()))
                            .coerceIn(0.35f, 1f)
                        alignedIntensity[dstIdx] = darkness
                    }
                }
            }
        }

        // Normalize thin canonical strokes slightly (1px dilation if strokes became very thin after scaling)
        val canonicalInkCount = alignedInk.count { it }
        val finalInk: BooleanArray
        val finalIntensity: FloatArray
        if (canonicalInkCount in 1 until (canonicalSize * canonicalSize / 25)) {
            finalInk = dilateByOne(alignedInk, canonicalSize)
            finalIntensity = alignedIntensity.copyOf()
            for (y in 0 until canonicalSize) {
                for (x in 0 until canonicalSize) {
                    val idx = y * canonicalSize + x
                    if (finalInk[idx] && !alignedInk[idx]) {
                        var best = 0f
                        if (x > 0) best = max(best, alignedIntensity[idx - 1])
                        if (x < canonicalSize - 1) best = max(best, alignedIntensity[idx + 1])
                        if (y > 0) best = max(best, alignedIntensity[idx - canonicalSize])
                        if (y < canonicalSize - 1) best = max(best, alignedIntensity[idx + canonicalSize])
                        finalIntensity[idx] = best * 0.75f
                    }
                }
            }
        } else {
            finalInk = alignedInk
            finalIntensity = alignedIntensity
        }

        return ProcessedSignature(
            width = canonicalSize,
            height = canonicalSize,
            alignedInk = finalInk,
            alignedIntensity = finalIntensity,
            rawBoxWidth = boxW,
            rawBoxHeight = boxH,
            rawInkCount = inkCount,
            inkDensity = inkDensity,
            avgStrokeWidth = avgStrokeWidth,
            slopeDegrees = slopeDeg,
            continuityScore = continuityScore,
            smoothnessScore = smoothnessScore,
            normCentroidX = normCx,
            normCentroidY = normCy,
            isReadable = true
        )
    }

    private fun downsampleIfNeeded(
        pixels: IntArray,
        w: Int,
        h: Int,
        maxDim: Int
    ): Triple<IntArray, Int, Int> {
        val longest = max(w, h)
        if (longest <= maxDim) return Triple(pixels, w, h)
        val scale = maxDim.toFloat() / longest.toFloat()
        val newW = max(16, (w * scale).roundToInt())
        val newH = max(16, (h * scale).roundToInt())
        val out = IntArray(newW * newH)
        for (ny in 0 until newH) {
            val sy = min(h - 1, (ny * h) / newH)
            for (nx in 0 until newW) {
                val sx = min(w - 1, (nx * w) / newW)
                out[ny * newW + nx] = pixels[sy * w + sx]
            }
        }
        return Triple(out, newW, newH)
    }

    private fun normalizeIllumination(gray: IntArray, w: Int, h: Int): IntArray {
        val gridCols = 8
        val gridRows = 8
        val cellW = max(1, w / gridCols)
        val cellH = max(1, h / gridRows)
        val cellBg = FloatArray(gridRows * gridCols)

        for (gy in 0 until gridRows) {
            val yStart = gy * cellH
            val yEnd = if (gy == gridRows - 1) h else min(h, (gy + 1) * cellH)
            for (gx in 0 until gridCols) {
                val xStart = gx * cellW
                val xEnd = if (gx == gridCols - 1) w else min(w, (gx + 1) * cellW)
                var maxCell = 0
                var sumBright = 0
                var count = 0
                val localHist = IntArray(256)
                for (y in yStart until yEnd) {
                    val row = y * w
                    for (x in xStart until xEnd) {
                        val v = gray[row + x]
                        localHist[v]++
                        if (v > maxCell) maxCell = v
                        sumBright += v
                        count++
                    }
                }
                val p90Cell = if (count > 0) percentileFromHist(localHist, count, 0.90f) else 255
                cellBg[gy * gridCols + gx] = max(40, p90Cell).toFloat()
            }
        }

        val out = IntArray(w * h)
        for (y in 0 until h) {
            val fy = ((y.toFloat() / max(1, h - 1)) * (gridRows - 1)).coerceIn(0f, (gridRows - 1).toFloat())
            val y0 = fy.toInt().coerceIn(0, gridRows - 1)
            val y1 = min(gridRows - 1, y0 + 1)
            val wy = fy - y0
            for (x in 0 until w) {
                val fx = ((x.toFloat() / max(1, w - 1)) * (gridCols - 1)).coerceIn(0f, (gridCols - 1).toFloat())
                val x0 = fx.toInt().coerceIn(0, gridCols - 1)
                val x1 = min(gridCols - 1, x0 + 1)
                val wx = fx - x0

                val bg00 = cellBg[y0 * gridCols + x0]
                val bg10 = cellBg[y0 * gridCols + x1]
                val bg01 = cellBg[y1 * gridCols + x0]
                val bg11 = cellBg[y1 * gridCols + x1]
                val bgTop = bg00 + (bg10 - bg00) * wx
                val bgBot = bg01 + (bg11 - bg01) * wx
                val localBg = max(40f, bgTop + (bgBot - bgTop) * wy)

                val idx = y * w + x
                out[idx] = ((gray[idx].toFloat() * 245f) / localBg).roundToInt().coerceIn(0, 255)
            }
        }
        return out
    }

    private fun percentileFromHist(hist: IntArray, total: Int, fraction: Float): Int {
        if (total <= 0) return 128
        val target = (total * fraction).toInt().coerceIn(0, total - 1)
        var cumulative = 0
        for (i in 0..255) {
            cumulative += hist[i]
            if (cumulative > target) return i
        }
        return 255
    }

    private fun computeOtsuThreshold(hist: IntArray, total: Int): Int {
        if (total <= 0) return 128
        var sum = 0.0
        for (i in 0..255) sum += i * hist[i].toDouble()

        var sumB = 0.0
        var wB = 0
        var maxVar = -1.0
        var threshold = 128

        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break

            sumB += t * hist[t].toDouble()
            val mB = sumB / wB
            val mF = (sum - sumB) / wF
            val betweenVar = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (betweenVar > maxVar) {
                maxVar = betweenVar
                threshold = t
            }
        }
        return threshold
    }

    private fun despeckleAndHeal(src: BooleanArray, w: Int, h: Int): BooleanArray {
        val despeckled = BooleanArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                var neighbors = 0
                for (dy in -1..1) {
                    val ny = y + dy
                    if (ny !in 0 until h) continue
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val nx = x + dx
                        if (nx in 0 until w && src[ny * w + nx]) neighbors++
                    }
                }
                despeckled[idx] = if (src[idx]) {
                    neighbors >= 2 // Keep pixels that belong to a stroke, drop isolated 0/1-neighbor speckles
                } else {
                    neighbors >= 7 // Heal tiny 1px pinholes inside thick strokes
                }
            }
        }
        return despeckled
    }

    private fun removeTinyComponents(src: BooleanArray, w: Int, h: Int, minComponentSize: Int): BooleanArray {
        val out = src.copyOf()
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        val componentIndices = IntArray(w * h)

        for (start in 0 until w * h) {
            if (!out[start] || visited[start]) continue
            var head = 0
            var tail = 0
            var compCount = 0
            queue[tail++] = start
            visited[start] = true

            while (head < tail) {
                val curr = queue[head++]
                componentIndices[compCount++] = curr
                val cx = curr % w
                val cy = curr / w
                for (dy in -1..1) {
                    val ny = cy + dy
                    if (ny !in 0 until h) continue
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val nx = cx + dx
                        if (nx in 0 until w) {
                            val nIdx = ny * w + nx
                            if (out[nIdx] && !visited[nIdx]) {
                                visited[nIdx] = true
                                queue[tail++] = nIdx
                            }
                        }
                    }
                }
            }

            if (compCount < minComponentSize) {
                for (k in 0 until compCount) {
                    out[componentIndices[k]] = false
                }
            }
        }
        return out
    }

    private fun countConnectedComponents(
        src: BooleanArray,
        w: Int,
        h: Int,
        minX: Int,
        maxX: Int,
        minY: Int,
        maxY: Int
    ): Int {
        val visited = BooleanArray(w * h)
        val queue = IntArray((maxX - minX + 1) * (maxY - minY + 1))
        var components = 0

        for (y in minY..maxY) {
            for (x in minX..maxX) {
                val start = y * w + x
                if (!src[start] || visited[start]) continue
                components++
                var head = 0
                var tail = 0
                queue[tail++] = start
                visited[start] = true
                while (head < tail) {
                    val curr = queue[head++]
                    val cx = curr % w
                    val cy = curr / w
                    for (dy in -1..1) {
                        val ny = cy + dy
                        if (ny !in minY..maxY) continue
                        for (dx in -1..1) {
                            if (dx == 0 && dy == 0) continue
                            val nx = cx + dx
                            if (nx in minX..maxX) {
                                val nIdx = ny * w + nx
                                if (src[nIdx] && !visited[nIdx]) {
                                    visited[nIdx] = true
                                    queue[tail++] = nIdx
                                }
                            }
                        }
                    }
                }
            }
        }
        return components
    }

    private fun dilateByOne(src: BooleanArray, size: Int): BooleanArray {
        val out = src.copyOf()
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (!src[y * size + x]) continue
                if (x > 0) out[y * size + x - 1] = true
                if (x < size - 1) out[y * size + x + 1] = true
                if (y > 0) out[(y - 1) * size + x] = true
                if (y < size - 1) out[(y + 1) * size + x] = true
            }
        }
        return out
    }

    private fun findBestTranslationShift(sample: BooleanArray, ref: BooleanArray, size: Int): Pair<Int, Int> {
        val refDilated = dilateRadius(ref, size, radius = 2)
        var bestDx = 0
        var bestDy = 0
        var bestHits = -1

        for (dy in -6..6 step 2) {
            for (dx in -6..6 step 2) {
                var hits = 0
                for (y in 0 until size) {
                    val sy = y - dy
                    if (sy !in 0 until size) continue
                    for (x in 0 until size) {
                        val sx = x - dx
                        if (sx !in 0 until size) continue
                        if (sample[sy * size + sx] && refDilated[y * size + x]) {
                            hits++
                        }
                    }
                }
                if (hits > bestHits) {
                    bestHits = hits
                    bestDx = dx
                    bestDy = dy
                }
            }
        }
        return bestDx to bestDy
    }

    private fun shiftBooleanGrid(src: BooleanArray, size: Int, dx: Int, dy: Int): BooleanArray {
        if (dx == 0 && dy == 0) return src
        val out = BooleanArray(size * size)
        for (y in 0 until size) {
            val sy = y - dy
            if (sy !in 0 until size) continue
            for (x in 0 until size) {
                val sx = x - dx
                if (sx in 0 until size) {
                    out[y * size + x] = src[sy * size + sx]
                }
            }
        }
        return out
    }

    private fun shiftFloatGrid(src: FloatArray, size: Int, dx: Int, dy: Int): FloatArray {
        if (dx == 0 && dy == 0) return src
        val out = FloatArray(size * size)
        for (y in 0 until size) {
            val sy = y - dy
            if (sy !in 0 until size) continue
            for (x in 0 until size) {
                val sx = x - dx
                if (sx in 0 until size) {
                    out[y * size + x] = src[sy * size + sx]
                }
            }
        }
        return out
    }

    private fun dilateRadius(src: BooleanArray, size: Int, radius: Int): BooleanArray {
        val out = BooleanArray(size * size)
        val rSq = radius * radius
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (!src[y * size + x]) continue
                for (dy in -radius..radius) {
                    val ny = y + dy
                    if (ny !in 0 until size) continue
                    for (dx in -radius..radius) {
                        if (dx * dx + dy * dy > rSq) continue
                        val nx = x + dx
                        if (nx in 0 until size) {
                            out[ny * size + nx] = true
                        }
                    }
                }
            }
        }
        return out
    }

    private fun computeTolerantOverlapScore(
        sample: BooleanArray,
        ref: BooleanArray,
        size: Int,
        radius: Int
    ): Float {
        val sampleDilated = dilateRadius(sample, size, radius)
        val refDilated = dilateRadius(ref, size, radius)

        var sampleMatched = 0
        var sampleTotal = 0
        var refMatched = 0
        var refTotal = 0

        for (i in 0 until size * size) {
            val s = sample[i]
            val r = ref[i]
            if (s) {
                sampleTotal++
                if (refDilated[i]) sampleMatched++
            }
            if (r) {
                refTotal++
                if (sampleDilated[i]) refMatched++
            }
        }

        if (sampleTotal == 0 || refTotal == 0) return 0f
        val precision = sampleMatched.toFloat() / sampleTotal.toFloat()
        val recall = refMatched.toFloat() / refTotal.toFloat()
        val f1 = if (precision + recall > 0f) (2f * precision * recall) / (precision + recall) else 0f
        return (f1 * 100f).coerceIn(0f, 100f)
    }

    private fun computeChamferSimilarity(sample: BooleanArray, ref: BooleanArray, size: Int): Float {
        val distToRef = computeDistanceTransform(ref, size)
        val distToSample = computeDistanceTransform(sample, size)

        var sumS2R = 0.0
        var countS = 0
        var sumR2S = 0.0
        var countR = 0

        for (i in 0 until size * size) {
            if (sample[i]) {
                sumS2R += distToRef[i]
                countS++
            }
            if (ref[i]) {
                sumR2S += distToSample[i]
                countR++
            }
        }
        if (countS == 0 || countR == 0) return 0f
        val meanSymDist = 0.5 * ((sumS2R / countS) + (sumR2S / countR))
        // 0px -> 100%, 2.5px -> ~74%, 6px -> ~48%, 15px -> ~16%
        return (exp(-meanSymDist / 8.2) * 100.0).toFloat().coerceIn(0f, 100f)
    }

    private fun computeDistanceTransform(mask: BooleanArray, size: Int): FloatArray {
        val inf = size * 2f
        val dist = FloatArray(size * size) { i -> if (mask[i]) 0f else inf }

        // Forward pass
        for (y in 0 until size) {
            for (x in 0 until size) {
                val idx = y * size + x
                var d = dist[idx]
                if (d == 0f) continue
                if (x > 0) d = min(d, dist[idx - 1] + 1f)
                if (y > 0) d = min(d, dist[idx - size] + 1f)
                if (x > 0 && y > 0) d = min(d, dist[idx - size - 1] + 1.414f)
                if (x < size - 1 && y > 0) d = min(d, dist[idx - size + 1] + 1.414f)
                dist[idx] = d
            }
        }

        // Backward pass
        for (y in size - 1 downTo 0) {
            for (x in size - 1 downTo 0) {
                val idx = y * size + x
                var d = dist[idx]
                if (x < size - 1) d = min(d, dist[idx + 1] + 1f)
                if (y < size - 1) d = min(d, dist[idx + size] + 1f)
                if (x < size - 1 && y < size - 1) d = min(d, dist[idx + size + 1] + 1.414f)
                if (x > 0 && y < size - 1) d = min(d, dist[idx + size - 1] + 1.414f)
                dist[idx] = d
            }
        }
        return dist
    }

    private fun computeSpatialZoneCosine(
        sample: BooleanArray,
        ref: BooleanArray,
        size: Int,
        gridDiv: Int
    ): Float {
        val cellSize = size / gridDiv
        val sVec = FloatArray(gridDiv * gridDiv)
        val rVec = FloatArray(gridDiv * gridDiv)

        for (y in 0 until size) {
            val gy = min(gridDiv - 1, y / cellSize)
            for (x in 0 until size) {
                val gx = min(gridDiv - 1, x / cellSize)
                val bin = gy * gridDiv + gx
                val idx = y * size + x
                if (sample[idx]) sVec[bin] += 1f
                if (ref[idx]) rVec[bin] += 1f
            }
        }
        return (cosineSimilarity(sVec, rVec) * 100f).coerceIn(0f, 100f)
    }

    private fun computeOrientationHistogramSimilarity(
        sampleIntensity: FloatArray,
        refIntensity: FloatArray,
        size: Int,
        subGrids: Int
    ): Float {
        val binsPerCell = 8
        val totalBins = subGrids * subGrids * binsPerCell
        val sHist = FloatArray(totalBins)
        val rHist = FloatArray(totalBins)
        val cellSpan = max(1, size / subGrids)

        for (y in 1 until size - 1) {
            val gy = min(subGrids - 1, y / cellSpan)
            for (x in 1 until size - 1) {
                val gx = min(subGrids - 1, x / cellSpan)
                val cellOffset = (gy * subGrids + gx) * binsPerCell

                accumulateSobel(sampleIntensity, size, x, y, sHist, cellOffset, binsPerCell)
                accumulateSobel(refIntensity, size, x, y, rHist, cellOffset, binsPerCell)
            }
        }

        return (cosineSimilarity(sHist, rHist) * 100f).coerceIn(0f, 100f)
    }

    private fun accumulateSobel(
        img: FloatArray,
        size: Int,
        x: Int,
        y: Int,
        hist: FloatArray,
        offset: Int,
        bins: Int
    ) {
        val tl = img[(y - 1) * size + (x - 1)]
        val tc = img[(y - 1) * size + x]
        val tr = img[(y - 1) * size + (x + 1)]
        val ml = img[y * size + (x - 1)]
        val mr = img[y * size + (x + 1)]
        val bl = img[(y + 1) * size + (x - 1)]
        val bc = img[(y + 1) * size + x]
        val br = img[(y + 1) * size + (x + 1)]

        val gx = (-tl + tr - 2f * ml + 2f * mr - bl + br)
        val gy = (-tl - 2f * tc - tr + bl + 2f * bc + br)
        val mag = sqrt(gx * gx + gy * gy)
        if (mag < 0.05f) return

        var angle = atan2(gy, gx) * 180.0 / PI
        if (angle < 0.0) angle += 180.0
        if (angle >= 180.0) angle -= 180.0
        val bin = ((angle / 180.0) * bins).toInt().coerceIn(0, bins - 1)
        hist[offset + bin] += mag
    }

    private fun computeProjectionProfileSimilarity(sample: BooleanArray, ref: BooleanArray, size: Int): Float {
        val sProjX = FloatArray(size)
        val rProjX = FloatArray(size)
        val sProjY = FloatArray(size)
        val rProjY = FloatArray(size)

        for (y in 0 until size) {
            for (x in 0 until size) {
                val idx = y * size + x
                if (sample[idx]) {
                    sProjX[x] += 1f
                    sProjY[y] += 1f
                }
                if (ref[idx]) {
                    rProjX[x] += 1f
                    rProjY[y] += 1f
                }
            }
        }
        val cosX = cosineSimilarity(sProjX, rProjX)
        val cosY = cosineSimilarity(sProjY, rProjY)
        return (((cosX + cosY) * 0.5f) * 100f).coerceIn(0f, 100f)
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-6) (dot / denom).toFloat().coerceIn(0f, 1f) else 0f
    }

    private fun buildDiffPixelBuffer(sample: BooleanArray, ref: BooleanArray, size: Int): IntArray {
        val refDilated = dilateRadius(ref, size, radius = 1)
        val sampleDilated = dilateRadius(sample, size, radius = 1)
        val out = IntArray(size * size)
        val bgWhite = 0xFFFAFAFA.toInt()
        val matchGreen = 0xFF10B981.toInt()
        val diffRed = 0xFFEF4444.toInt()
        val refBlue = 0xFF2563EB.toInt()

        for (i in 0 until size * size) {
            val s = sample[i]
            val r = ref[i]
            out[i] = when {
                (s && refDilated[i]) || (r && sampleDilated[i]) -> matchGreen
                s && !refDilated[i] -> diffRed
                r && !sampleDilated[i] -> refBlue
                else -> bgWhite
            }
        }
        return out
    }

    private fun unreadableResult(w: Int, h: Int, issue: String): ProcessedSignature {
        return ProcessedSignature(
            width = w,
            height = h,
            alignedInk = BooleanArray(0),
            alignedIntensity = FloatArray(0),
            rawBoxWidth = 0,
            rawBoxHeight = 0,
            rawInkCount = 0,
            inkDensity = 0f,
            avgStrokeWidth = 0f,
            slopeDegrees = 0f,
            continuityScore = 0f,
            smoothnessScore = 0f,
            normCentroidX = 0.5f,
            normCentroidY = 0.5f,
            isReadable = false,
            qualityIssue = issue
        )
    }

    private fun round1(v: Float): Float = (v * 10f).roundToInt() / 10f

    companion object {
        const val CANONICAL_SIZE = 160
    }
}
