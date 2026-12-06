package com.example

import com.example.data.engine.SignatureBiometricEngine
import com.example.data.evaluation.BiometricEvaluationCalculator
import com.example.data.evaluation.EvaluationPairResult
import com.example.data.evaluation.ParsedSignatureFile
import com.example.data.model.VerificationVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

class BiometricEvaluationCalculatorTest {

    @Test
    fun parseSignatureFilename_parsesGenuineAndForgedOwnerAndSampleIds() {
        val g = BiometricEvaluationCalculator.parseSignatureFilename(
            filename = "Genuine 12_5.jpg",
            identifier = "/tmp/Genuine 12_5.jpg"
        )
        assertNotNull(g)
        assertEquals(VerificationVerdict.ASLI, g!!.label)
        assertEquals(12, g.ownerId)
        assertEquals(5, g.sampleNumber)

        val f = BiometricEvaluationCalculator.parseSignatureFilename(
            filename = "Forged 7_3.jpg",
            identifier = "/tmp/Forged 7_3.jpg"
        )
        assertNotNull(f)
        assertEquals(VerificationVerdict.PALSU, f!!.label)
        assertEquals(7, f.ownerId)
        assertEquals(3, f.sampleNumber)
    }

    @Test
    fun buildOwnerMatchedPairs_neverPairsDifferentOwners_andFlagsSameSampleNumber() {
        val tests = listOf(
            ParsedSignatureFile("Genuine 1_1.jpg", VerificationVerdict.ASLI, 1, 1, "t1"),
            ParsedSignatureFile("Forged 1_2.jpg", VerificationVerdict.PALSU, 1, 2, "t2"),
            ParsedSignatureFile("Genuine 2_1.jpg", VerificationVerdict.ASLI, 2, 1, "t3")
        )
        val refs = listOf(
            ParsedSignatureFile("Genuine 1_1.jpg", VerificationVerdict.ASLI, 1, 1, "r1"),
            ParsedSignatureFile("Genuine 1_3.jpg", VerificationVerdict.ASLI, 1, 3, "r2"),
            ParsedSignatureFile("Forged 1_4.jpg", VerificationVerdict.PALSU, 1, 4, "r_forged"), // must be excluded
            ParsedSignatureFile("Genuine 2_2.jpg", VerificationVerdict.ASLI, 2, 2, "r3")
        )

        val pairs = BiometricEvaluationCalculator.buildOwnerMatchedPairs(tests, refs)

        // Owner 1: 2 test * 2 genuine refs = 4 pairs; Owner 2: 1 test * 1 genuine ref = 1 pair -> 5 total
        assertEquals(5, pairs.size)
        assertTrue(pairs.all { it.testImage.ownerId == it.referenceImage.ownerId })
        assertTrue(pairs.all { it.referenceImage.label == VerificationVerdict.ASLI })
        assertEquals(1, pairs.count { it.isSameSampleNumber })
        assertEquals(4, pairs.count { !it.isSameSampleNumber })
    }

    @Test
    fun parsePairsFromCsv_filtersMismatchedOwnersAndParsesHeaders() {
        val tests = listOf(
            ParsedSignatureFile("Genuine 1_1.jpg", VerificationVerdict.ASLI, 1, 1, "t1"),
            ParsedSignatureFile("Forged 2_1.jpg", VerificationVerdict.PALSU, 2, 1, "t2")
        )
        val refs = listOf(
            ParsedSignatureFile("Genuine 1_2.jpg", VerificationVerdict.ASLI, 1, 2, "r1"),
            ParsedSignatureFile("Genuine 2_2.jpg", VerificationVerdict.ASLI, 2, 2, "r2")
        )
        val csv = """
            filename_test,filename_reference
            Genuine 1_1.jpg,Genuine 1_2.jpg
            Genuine 1_1.jpg,Genuine 2_2.jpg
            Forged 2_1.jpg,Genuine 2_2.jpg
        """.trimIndent()

        val pairs = BiometricEvaluationCalculator.parsePairsFromCsv(csv, tests, refs)
        assertEquals(2, pairs.size)
        assertTrue(pairs.all { it.testImage.ownerId == it.referenceImage.ownerId })
    }

    @Test
    fun buildOwnerMatchedPairs_andParsePairsFromCsv_deduplicateByIdentityAndKeepDistinctRelativePaths() {
        val tests = listOf(
            ParsedSignatureFile("Genuine 1_1.jpg", VerificationVerdict.ASLI, 1, 1, "/a/Genuine 1_1.jpg", "sub_a/Genuine 1_1.jpg"),
            // Exact duplicate of sub_a file
            ParsedSignatureFile("Genuine 1_1.jpg", VerificationVerdict.ASLI, 1, 1, "/a/Genuine 1_1.jpg", "sub_a/Genuine 1_1.jpg"),
            // Different file with same filename in a different subfolder
            ParsedSignatureFile("Genuine 1_1.jpg", VerificationVerdict.ASLI, 1, 1, "/b/Genuine 1_1.jpg", "sub_b/Genuine 1_1.jpg")
        )
        val refs = listOf(
            ParsedSignatureFile("Genuine 1_2.jpg", VerificationVerdict.ASLI, 1, 2, "/r/Genuine 1_2.jpg", "owner_1/Genuine 1_2.jpg"),
            ParsedSignatureFile("Genuine 1_2.jpg", VerificationVerdict.ASLI, 1, 2, "/r/Genuine 1_2.jpg", "owner_1/Genuine 1_2.jpg")
        )

        val autoPairs = BiometricEvaluationCalculator.buildOwnerMatchedPairs(tests, refs)
        assertEquals(2, autoPairs.size)
        assertEquals("sub_a/Genuine 1_1.jpg", autoPairs[0].testImage.relativePath)
        assertEquals("sub_b/Genuine 1_1.jpg", autoPairs[1].testImage.relativePath)

        val csv = """
            file_test,file_ref
            sub_a/Genuine 1_1.jpg,owner_1/Genuine 1_2.jpg
            sub_a/Genuine 1_1.jpg,owner_1/Genuine 1_2.jpg
            sub_b/Genuine 1_1.jpg,owner_1/Genuine 1_2.jpg
        """.trimIndent()
        val csvPairs = BiometricEvaluationCalculator.parsePairsFromCsv(csv, tests, refs)
        assertEquals(2, csvPairs.size)
    }

    @Test
    fun parsePairsFromCsv_stripsUtf8BomAndSupportsHeaderAliases() {
        val tests = listOf(
            ParsedSignatureFile("Genuine 3_1.jpg", VerificationVerdict.ASLI, 3, 1, "t3")
        )
        val refs = listOf(
            ParsedSignatureFile("Genuine 3_2.jpg", VerificationVerdict.ASLI, 3, 2, "r3")
        )

        val bomCsv = "\uFEFFtest,reference\nGenuine 3_1.jpg,Genuine 3_2.jpg\n"
        val pairs1 = BiometricEvaluationCalculator.parsePairsFromCsv(bomCsv, tests, refs)
        assertEquals(1, pairs1.size)

        val aliasCsv = "\uFEFFfile_test,file_ref\nGenuine 3_1.jpg,Genuine 3_2.jpg\n"
        val pairs2 = BiometricEvaluationCalculator.parsePairsFromCsv(aliasCsv, tests, refs)
        assertEquals(1, pairs2.size)
    }

    @Test
    fun parsePairsFromCsv_rejectsFeatureCsvAndUnrecognizedHeadersWithoutFallback() {
        val tests = listOf(
            ParsedSignatureFile("Genuine 1_1.jpg", VerificationVerdict.ASLI, 1, 1, "t1")
        )
        val refs = listOf(
            ParsedSignatureFile("Genuine 1_2.jpg", VerificationVerdict.ASLI, 1, 2, "r1")
        )

        val featureCsvByContent = """
            filename,label,glcm_contrast,glcm_energy,total_features
            Genuine 1_1.jpg,asli,0.45,0.12,80
        """.trimIndent()
        assertEquals(0, BiometricEvaluationCalculator.parsePairsFromCsv(featureCsvByContent, tests, refs).size)

        val featureCsvByFilename = "test,reference\nGenuine 1_1.jpg,Genuine 1_2.jpg\n"
        assertEquals(
            0,
            BiometricEvaluationCalculator.parsePairsFromCsv(
                csvContent = featureCsvByFilename,
                testImages = tests,
                referenceImages = refs,
                csvFilename = "signature_features.csv"
            ).size
        )

        // Headerless or unrecognized column names must NOT fall back to columns 0 & 1
        val headerlessCsv = "Genuine 1_1.jpg,Genuine 1_2.jpg\nGenuine 1_1.jpg,Genuine 1_2.jpg\n"
        assertEquals(0, BiometricEvaluationCalculator.parsePairsFromCsv(headerlessCsv, tests, refs).size)

        val unknownHeaderCsv = "col_a,col_b\nGenuine 1_1.jpg,Genuine 1_2.jpg\n"
        assertEquals(0, BiometricEvaluationCalculator.parsePairsFromCsv(unknownHeaderCsv, tests, refs).size)
    }

    @Test
    fun parseSignatureFilename_ignoresUnsupportedNonImageFiles() {
        assertNull(
            BiometricEvaluationCalculator.parseSignatureFilename(
                filename = "catatan_1_1.txt",
                identifier = "/tmp/catatan_1_1.txt",
                folderHintLabel = VerificationVerdict.ASLI
            )
        )
        assertNull(
            BiometricEvaluationCalculator.parseSignatureFilename(
                filename = "signature_1_2.csv",
                identifier = "/tmp/signature_1_2.csv",
                folderHintLabel = VerificationVerdict.PALSU
            )
        )
    }

    @Test
    fun computeMetrics_reportsSuspiciousSeparatelyAndNeverCountsItCorrect() {
        val sampleResults = listOf(
            // TP (actual ASLI, pred ASLI)
            makePairResult("Genuine 1_1.jpg", "Genuine 1_1.jpg", 1, true, VerificationVerdict.ASLI, VerificationVerdict.ASLI, 82f),
            // FN (actual ASLI, pred PALSU)
            makePairResult("Genuine 1_1.jpg", "Genuine 1_2.jpg", 1, false, VerificationVerdict.ASLI, VerificationVerdict.PALSU, 40f),
            // Suspicious on ASLI (must NOT be counted as correct; lowers accuracy & recall)
            makePairResult("Genuine 1_1.jpg", "Genuine 1_3.jpg", 1, false, VerificationVerdict.ASLI, VerificationVerdict.MENCURIGAKAN, 61f),
            // TN (actual PALSU, pred PALSU)
            makePairResult("Forged 1_1.jpg", "Genuine 1_1.jpg", 1, true, VerificationVerdict.PALSU, VerificationVerdict.PALSU, 35f),
            // FP (actual PALSU, pred ASLI)
            makePairResult("Forged 1_1.jpg", "Genuine 1_2.jpg", 1, false, VerificationVerdict.PALSU, VerificationVerdict.ASLI, 75f),
            // Suspicious on PALSU
            makePairResult("Forged 1_1.jpg", "Genuine 1_3.jpg", 1, false, VerificationVerdict.PALSU, VerificationVerdict.MENCURIGAKAN, 58f)
        )

        val metrics = BiometricEvaluationCalculator.computeMetrics("Semua Pasangan", sampleResults)

        assertEquals(6, metrics.totalPairsEvaluated)
        assertEquals(6, metrics.successfulPairsCount)
        assertEquals(0, metrics.failedPairsCount)
        assertEquals(2, metrics.uniqueTestImagesCount)
        assertEquals(2, metrics.correctCount) // only TP + TN
        // Accuracy = 2/6 = 33.33%
        assertEquals(33.33, metrics.accuracyPercent, 0.05)
        // Precision = TP / (TP + FP) = 1 / (1 + 1) = 50%
        assertEquals(50.0, metrics.precisionPercent, 0.05)
        // Recall = TP / (TP + FN + suspAsli) = 1 / 3 = 33.33%
        assertEquals(33.33, metrics.recallPercent, 0.05)

        val cm = metrics.confusionMatrix
        assertEquals(1, cm.truePositive)
        assertEquals(1, cm.falseNegative)
        assertEquals(1, cm.suspiciousOnAsli)
        assertEquals(1, cm.trueNegative)
        assertEquals(1, cm.falsePositive)
        assertEquals(1, cm.suspiciousOnPalsu)
        assertEquals(2, cm.predictedAsliCount)
        assertEquals(2, cm.predictedPalsuCount)
        assertEquals(2, cm.predictedSuspiciousCount)
    }

    @Test
    fun exportResultsToCsv_producesExact14ColumnsAndEscapesNotes() {
        val rows = listOf(
            makePairResult(
                filenameTest = "Genuine 1_1.jpg",
                filenameRef = "Genuine 1_2.jpg",
                ownerId = 1,
                sameSample = false,
                actual = VerificationVerdict.ASLI,
                predicted = VerificationVerdict.MENCURIGAKAN,
                score = 62.5f,
                qualityNote = "Catatan, dengan \"kutipan\""
            )
        )
        val csv = BiometricEvaluationCalculator.exportResultsToCsv(rows)
        val lines = csv.trim().lines()
        assertEquals(2, lines.size)
        assertEquals(
            "filename_test,filename_reference,owner_id,actual_label,predicted_label,similarity_score,structural_similarity,stroke_direction_similarity,aspect_proportion_match,pixel_density_consistency,stroke_continuity,slope_similarity,is_correct,quality_note",
            lines[0]
        )
        assertTrue(lines[1].startsWith("Genuine 1_1.jpg,Genuine 1_2.jpg,1,ASLI,MENCURIGAKAN,62.50,"))
        assertTrue(lines[1].endsWith(",false,\"Catatan, dengan \"\"kutipan\"\"\""))
    }

    @Test
    fun miniPipelineWithRealEngine_buildsSplitAndOwnerAndUniqueTestSummaries() {
        val engine = SignatureBiometricEngine()
        val ref1 = drawCurve(seedOffset = 0f, forged = false)
        val ref2 = drawCurve(seedOffset = 1.5f, forged = false)
        val testGenuine = drawCurve(seedOffset = 1.0f, forged = false)
        val testForged = drawCurve(seedOffset = 0f, forged = true)

        val testFiles = listOf(
            ParsedSignatureFile("Genuine 1_1.jpg", VerificationVerdict.ASLI, 1, 1, "tg"),
            ParsedSignatureFile("Forged 1_2.jpg", VerificationVerdict.PALSU, 1, 2, "tf")
        )
        val refFiles = listOf(
            ParsedSignatureFile("Genuine 1_1.jpg", VerificationVerdict.ASLI, 1, 1, "r1"),
            ParsedSignatureFile("Genuine 1_2.jpg", VerificationVerdict.ASLI, 1, 2, "r2")
        )
        val pixelsById = mapOf("tg" to testGenuine, "tf" to testForged, "r1" to ref1, "r2" to ref2)

        val pairs = BiometricEvaluationCalculator.buildOwnerMatchedPairs(testFiles, refFiles)
        assertEquals(4, pairs.size)

        val pairResults = pairs.map { pair ->
            val out = engine.compareArgbBuffers(
                samplePixels = pixelsById.getValue(pair.testImage.identifier),
                sampleW = 320,
                sampleH = 180,
                refPixels = pixelsById.getValue(pair.referenceImage.identifier),
                refW = 320,
                refH = 180,
                thresholdPercent = BiometricEvaluationCalculator.DEFAULT_EVALUATION_THRESHOLD
            )
            EvaluationPairResult(
                filenameTest = pair.testImage.filename,
                filenameReference = pair.referenceImage.filename,
                ownerId = pair.ownerId,
                testSampleNumber = pair.testImage.sampleNumber,
                refSampleNumber = pair.referenceImage.sampleNumber,
                isSameSampleNumber = pair.isSameSampleNumber,
                actualLabel = pair.testImage.label,
                predictedLabel = out.verdict,
                similarityScore = out.biometrics.overallScore,
                structuralSimilarity = out.biometrics.structuralSimilarity,
                strokeDirectionSimilarity = out.biometrics.strokeDirectionSimilarity,
                aspectProportionMatch = out.biometrics.aspectProportionMatch,
                pixelDensityConsistency = out.biometrics.pixelDensityConsistency,
                strokeContinuity = out.biometrics.strokeContinuity,
                slopeSimilarity = out.biometrics.slopeSimilarity,
                isCorrect = out.biometrics.isReadable && out.verdict == pair.testImage.label,
                isProcessingFailed = !out.biometrics.isReadable,
                qualityNote = out.biometrics.qualityNote
            )
        }

        val report = BiometricEvaluationCalculator.buildReport(
            datasetSourceDescription = "Synthetic Unit Pipeline",
            totalPairsExpected = pairs.size,
            uniqueReferenceImagesCount = refFiles.size,
            pairResults = pairResults,
            failedNotes = emptyList(),
            durationMs = 10L
        )

        assertEquals(2, report.uniqueTestImagesCount)
        assertEquals(4, report.allPairsMetrics.totalPairsEvaluated)
        assertEquals(2, report.sameSamplePairsMetrics.totalPairsEvaluated)
        assertEquals(2, report.differentSamplePairsMetrics.totalPairsEvaluated)
        assertEquals(1, report.perOwnerSummaries.size)
        assertEquals(2, report.perTestImageSummaries.size)
        assertFalse(report.perTestImageSummaries.isEmpty())
    }

    private fun makePairResult(
        filenameTest: String,
        filenameRef: String,
        ownerId: Int,
        sameSample: Boolean,
        actual: VerificationVerdict,
        predicted: VerificationVerdict,
        score: Float,
        qualityNote: String = ""
    ) = EvaluationPairResult(
        filenameTest = filenameTest,
        filenameReference = filenameRef,
        ownerId = ownerId,
        testSampleNumber = 1,
        refSampleNumber = if (sameSample) 1 else 2,
        isSameSampleNumber = sameSample,
        actualLabel = actual,
        predictedLabel = predicted,
        similarityScore = score,
        structuralSimilarity = score,
        strokeDirectionSimilarity = score,
        aspectProportionMatch = score,
        pixelDensityConsistency = score,
        strokeContinuity = score,
        slopeSimilarity = score,
        isCorrect = actual == predicted,
        isProcessingFailed = false,
        qualityNote = qualityNote
    )

    private fun drawCurve(seedOffset: Float, forged: Boolean): IntArray {
        val w = 320
        val h = 180
        val px = IntArray(w * h) { 0xFFF8FAFC.toInt() }
        val pts = if (!forged) {
            (0..60).map { i ->
                val t = i / 60f
                (45f + t * 220f) to (90f - 32f * sin(t * PI * 2.5).toFloat() + seedOffset)
            }
        } else {
            listOf(110f to 20f, 115f to 160f, 165f to 25f, 170f to 155f, 215f to 30f)
        }
        for (i in 0 until pts.size - 1) {
            val (x0, y0) = pts[i]
            val (x1, y1) = pts[i + 1]
            val steps = max(1, max(abs(x1 - x0), abs(y1 - y0)).roundToInt() * 2)
            for (s in 0..steps) {
                val t = s.toFloat() / steps
                val cx = (x0 + (x1 - x0) * t).roundToInt()
                val cy = (y0 + (y1 - y0) * t).roundToInt()
                for (oy in -2..2) for (ox in -2..2) {
                    val nx = cx + ox
                    val ny = cy + oy
                    if (nx in 0 until w && ny in 0 until h) px[ny * w + nx] = 0xFF141E3C.toInt()
                }
            }
        }
        return px
    }
}
