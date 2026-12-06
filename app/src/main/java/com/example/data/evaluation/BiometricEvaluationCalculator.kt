package com.example.data.evaluation

import com.example.data.model.VerificationVerdict
import java.util.Locale

object BiometricEvaluationCalculator {

    const val DEFAULT_EVALUATION_THRESHOLD = 70

    private val genuineOrForgedPattern = Regex(
        pattern = """^(genuine|forged|asli|palsu)[\s_-]+(\d+)[_-](\d+)\.(jpg|jpeg|png|bmp|webp)$""",
        option = RegexOption.IGNORE_CASE
    )

    private val genericPairNumbersPattern = Regex(
        pattern = """(\d+)[_-](\d+)"""
    )

    private val supportedImageExtensions = setOf("jpg", "jpeg", "png", "bmp", "webp")

    private val testColCandidates = setOf(
        "filename_test", "test_filename", "test_file", "file_test", "test",
        "sample_file", "sample", "filename_sample", "sample_filename",
        "test_image", "image_test"
    )

    private val refColCandidates = setOf(
        "filename_reference", "reference_filename", "ref_filename", "reference_file",
        "ref_file", "file_ref", "file_reference", "reference", "ref",
        "reference_image", "image_ref"
    )

    private val featureCsvHeaderMarkers = setOf(
        "total_features", "glcm_contrast", "glcm_dissimilarity", "glcm_homogeneity",
        "glcm_energy", "glcm_correlation", "glcm_asm"
    )

    fun isSupportedImageFilename(filename: String): Boolean {
        val ext = filename.trim().substringAfterLast('.', "").lowercase(Locale.US)
        return ext in supportedImageExtensions
    }

    fun isFeatureCsvFilename(filename: String): Boolean {
        val name = filename.trim().lowercase(Locale.US)
        return name == "signature_features.csv" ||
            (name.contains("signature_features") && name.endsWith(".csv"))
    }

    fun parseSignatureFilename(
        filename: String,
        identifier: String,
        folderHintLabel: VerificationVerdict? = null,
        relativePath: String = filename
    ): ParsedSignatureFile? {
        val cleanName = filename.trim()
        if (!isSupportedImageFilename(cleanName)) return null
        val normalizedRelPath = normalizeRelativePath(relativePath.ifBlank { cleanName })

        val match = genuineOrForgedPattern.matchEntire(cleanName)
        if (match != null) {
            val prefix = match.groupValues[1].lowercase(Locale.US)
            val ownerId = match.groupValues[2].toIntOrNull() ?: return null
            val sampleNum = match.groupValues[3].toIntOrNull() ?: return null
            val label = when (prefix) {
                "genuine", "asli" -> VerificationVerdict.ASLI
                "forged", "palsu" -> VerificationVerdict.PALSU
                else -> folderHintLabel ?: return null
            }
            return ParsedSignatureFile(
                filename = cleanName,
                label = label,
                ownerId = ownerId,
                sampleNumber = sampleNum,
                identifier = identifier,
                relativePath = normalizedRelPath
            )
        }

        // Fallback if placed inside asli/ or palsu/ subfolder with an alternative prefix (e.g. forgeries_1_1.png)
        if (folderHintLabel == VerificationVerdict.ASLI || folderHintLabel == VerificationVerdict.PALSU) {
            val numMatch = genericPairNumbersPattern.find(cleanName) ?: return null
            val ownerId = numMatch.groupValues[1].toIntOrNull() ?: return null
            val sampleNum = numMatch.groupValues[2].toIntOrNull() ?: return null
            return ParsedSignatureFile(
                filename = cleanName,
                label = folderHintLabel,
                ownerId = ownerId,
                sampleNumber = sampleNum,
                identifier = identifier,
                relativePath = normalizedRelPath
            )
        }

        return null
    }

    /**
     * Memasangkan setiap gambar test dengan seluruh gambar referensi asli (train/asli)
     * yang memiliki ID pemilik (ownerId) yang sama. Tidak pernah membandingkan pemilik berbeda.
     */
    fun buildOwnerMatchedPairs(
        testImages: List<ParsedSignatureFile>,
        referenceImages: List<ParsedSignatureFile>
    ): List<EvaluationPair> {
        val uniqueRefs = referenceImages
            .filter { it.label == VerificationVerdict.ASLI }
            .distinctBy { fileIdentityKey(it) }
            .sortedWith(
                compareBy<ParsedSignatureFile> { it.ownerId }
                    .thenBy { it.sampleNumber }
                    .thenBy { normalizeRelativePath(it.relativePath).lowercase(Locale.US) }
                    .thenBy { it.filename.lowercase(Locale.US) }
                    .thenBy { it.identifier }
            )
        val genuineRefsByOwner = uniqueRefs.groupBy { it.ownerId }

        val sortedTests = testImages
            .distinctBy { fileIdentityKey(it) }
            .sortedWith(
                compareBy<ParsedSignatureFile> { it.ownerId }
                    .thenBy { if (it.label == VerificationVerdict.ASLI) 0 else 1 }
                    .thenBy { it.sampleNumber }
                    .thenBy { normalizeRelativePath(it.relativePath).lowercase(Locale.US) }
                    .thenBy { it.filename.lowercase(Locale.US) }
                    .thenBy { it.identifier }
            )

        val pairs = ArrayList<EvaluationPair>()
        val seenPairs = HashSet<Pair<String, String>>()
        for (test in sortedTests) {
            val ownerRefs = genuineRefsByOwner[test.ownerId].orEmpty()
            val testKey = fileIdentityKey(test)
            for (ref in ownerRefs) {
                val refKey = fileIdentityKey(ref)
                if (!seenPairs.add(testKey to refKey)) continue
                pairs.add(
                    EvaluationPair(
                        testImage = test,
                        referenceImage = ref,
                        ownerId = test.ownerId,
                        isSameSampleNumber = (test.sampleNumber == ref.sampleNumber)
                    )
                )
            }
        }
        return pairs
    }

    /**
     * Memuat daftar pasangan dari file CSV (jika disediakan dalam folder dataset),
     * dengan validasi ketat bahwa ownerId gambar test dan referensi harus sama.
     * Menolak CSV fitur (seperti signature_features.csv) dan CSV tanpa header manifest yang valid.
     */
    fun parsePairsFromCsv(
        csvContent: String,
        testImages: List<ParsedSignatureFile>,
        referenceImages: List<ParsedSignatureFile>,
        csvFilename: String? = null
    ): List<EvaluationPair> {
        if (csvFilename != null && isFeatureCsvFilename(csvFilename)) {
            return emptyList()
        }

        val cleanedContent = csvContent.removePrefix("\uFEFF")
        val lines = cleanedContent.lineSequence()
            .map { it.removePrefix("\uFEFF").trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.size < 2) return emptyList()

        val headerCols = splitCsvLine(lines.first()).map {
            it.removePrefix("\uFEFF").trim().lowercase(Locale.US)
        }

        // Tolak CSV fitur (mis. signature_features.csv dengan puluhan kolom GLCM/fitur statistik)
        val hasFeatureMarker = headerCols.any { col ->
            col in featureCsvHeaderMarkers || col.startsWith("feature_") || col.startsWith("glcm_")
        }
        if (hasFeatureMarker || headerCols.size > 15) {
            return emptyList()
        }

        val testIdx = headerCols.indexOfFirst { it in testColCandidates }
        val refIdx = headerCols.indexOfFirst { it in refColCandidates }
        // Jangan pernah fallback ke kolom 0 & 1 jika struktur header tidak dikenali sebagai manifest pasangan
        if (testIdx < 0 || refIdx < 0 || testIdx == refIdx) {
            return emptyList()
        }

        val genuineRefs = referenceImages.filter { it.label == VerificationVerdict.ASLI }
        val testIndex = buildLookupIndex(testImages)
        val refIndex = buildLookupIndex(genuineRefs)

        val pairs = ArrayList<EvaluationPair>()
        val seenPairs = HashSet<Pair<String, String>>()
        for (i in 1 until lines.size) {
            val cols = splitCsvLine(lines[i])
            if (cols.size <= maxOf(testIdx, refIdx)) continue

            val rawTest = cols[testIdx].trim()
            val rawRef = cols[refIdx].trim()
            if (rawTest.isEmpty() || rawRef.isEmpty()) continue

            val testFile = resolveLookupFile(rawTest, testIndex) ?: continue
            val refFile = resolveLookupFile(rawRef, refIndex) ?: continue
            if (testFile.ownerId != refFile.ownerId) continue

            val pairKey = fileIdentityKey(testFile) to fileIdentityKey(refFile)
            if (!seenPairs.add(pairKey)) continue

            pairs.add(
                EvaluationPair(
                    testImage = testFile,
                    referenceImage = refFile,
                    ownerId = testFile.ownerId,
                    isSameSampleNumber = (testFile.sampleNumber == refFile.sampleNumber)
                )
            )
        }
        return pairs.sortedWith(
            compareBy<EvaluationPair> { it.ownerId }
                .thenBy { if (it.testImage.label == VerificationVerdict.ASLI) 0 else 1 }
                .thenBy { normalizeRelativePath(it.testImage.relativePath).lowercase(Locale.US) }
                .thenBy { it.testImage.filename.lowercase(Locale.US) }
                .thenBy { normalizeRelativePath(it.referenceImage.relativePath).lowercase(Locale.US) }
                .thenBy { it.referenceImage.filename.lowercase(Locale.US) }
        )
    }

    private data class FileLookupIndex(
        val byRelativePath: Map<String, ParsedSignatureFile>,
        val byFilename: Map<String, List<ParsedSignatureFile>>,
        val all: List<ParsedSignatureFile>
    )

    private fun buildLookupIndex(files: List<ParsedSignatureFile>): FileLookupIndex {
        val byRel = HashMap<String, ParsedSignatureFile>()
        val byName = HashMap<String, MutableList<ParsedSignatureFile>>()
        for (f in files) {
            val relKey = normalizeRelativePath(f.relativePath).lowercase(Locale.US)
            byRel.putIfAbsent(relKey, f)
            val nameKey = f.filename.trim().lowercase(Locale.US)
            byName.getOrPut(nameKey) { ArrayList() }.add(f)
        }
        return FileLookupIndex(byRel, byName, files)
    }

    private fun resolveLookupFile(rawPathOrName: String, index: FileLookupIndex): ParsedSignatureFile? {
        val normalized = normalizeRelativePath(rawPathOrName).lowercase(Locale.US)
        index.byRelativePath[normalized]?.let { return it }

        if (normalized.contains('/')) {
            val suffixMatches = index.all.filter { f ->
                val rel = normalizeRelativePath(f.relativePath).lowercase(Locale.US)
                normalized.endsWith("/$rel") || rel.endsWith("/$normalized")
            }
            if (suffixMatches.size == 1) return suffixMatches.first()
        }

        val bareName = normalized.substringAfterLast('/')
        val nameMatches = index.byFilename[bareName].orEmpty()
        return if (nameMatches.size == 1) nameMatches.first() else nameMatches.firstOrNull()
    }

    private fun normalizeRelativePath(path: String): String {
        return path.trim()
            .replace('\\', '/')
            .trimStart('/')
            .removePrefix("./")
    }

    private fun fileIdentityKey(file: ParsedSignatureFile): String {
        val rel = normalizeRelativePath(file.relativePath.ifBlank { file.filename }).lowercase(Locale.US)
        val id = file.identifier.trim().lowercase(Locale.US)
        return "$rel::$id"
    }

    fun computeMetrics(
        subsetName: String,
        results: List<EvaluationPairResult>
    ): EvaluationMetricsSummary {
        val successful = results.filter { !it.isProcessingFailed }
        val failedCount = results.size - successful.size

        var tp = 0
        var fn = 0
        var tn = 0
        var fp = 0
        var suspAsli = 0
        var suspPalsu = 0

        for (r in successful) {
            when (r.actualLabel) {
                VerificationVerdict.ASLI -> when (r.predictedLabel) {
                    VerificationVerdict.ASLI -> tp++
                    VerificationVerdict.PALSU -> fn++
                    VerificationVerdict.MENCURIGAKAN -> suspAsli++
                }
                VerificationVerdict.PALSU -> when (r.predictedLabel) {
                    VerificationVerdict.ASLI -> fp++
                    VerificationVerdict.PALSU -> tn++
                    VerificationVerdict.MENCURIGAKAN -> suspPalsu++
                }
                VerificationVerdict.MENCURIGAKAN -> Unit
            }
        }

        val predictedAsli = tp + fp
        val predictedPalsu = tn + fn
        val predictedSuspicious = suspAsli + suspPalsu
        val correctCount = tp + tn
        val evaluatedCount = successful.size

        // MENCURIGAKAN tidak pernah dihitung benar dan tetap masuk penyebut akurasi & recall.
        val accuracy = if (evaluatedCount > 0) (correctCount.toDouble() / evaluatedCount.toDouble()) * 100.0 else 0.0
        val precision = if (tp + fp > 0) (tp.toDouble() / (tp + fp).toDouble()) * 100.0 else 0.0
        val totalActualAsli = tp + fn + suspAsli
        val recall = if (totalActualAsli > 0) (tp.toDouble() / totalActualAsli.toDouble()) * 100.0 else 0.0
        val f1 = if (precision + recall > 0.0) (2.0 * precision * recall) / (precision + recall) else 0.0

        val uniqueTestCount = results.map { it.testRelativePath.ifBlank { it.filenameTest } }.toSet().size

        return EvaluationMetricsSummary(
            subsetName = subsetName,
            totalPairsEvaluated = results.size,
            successfulPairsCount = evaluatedCount,
            failedPairsCount = failedCount,
            uniqueTestImagesCount = uniqueTestCount,
            correctCount = correctCount,
            accuracyPercent = round2(accuracy),
            precisionPercent = round2(precision),
            recallPercent = round2(recall),
            f1ScorePercent = round2(f1),
            confusionMatrix = ConfusionMatrixStats(
                truePositive = tp,
                falseNegative = fn,
                trueNegative = tn,
                falsePositive = fp,
                suspiciousOnAsli = suspAsli,
                suspiciousOnPalsu = suspPalsu,
                predictedAsliCount = predictedAsli,
                predictedPalsuCount = predictedPalsu,
                predictedSuspiciousCount = predictedSuspicious,
                failedCount = failedCount
            )
        )
    }

    fun buildReport(
        datasetSourceDescription: String,
        totalPairsExpected: Int,
        uniqueReferenceImagesCount: Int,
        pairResults: List<EvaluationPairResult>,
        failedNotes: List<String>,
        durationMs: Long
    ): BiometricEvaluationReport {
        val uniqueTests = pairResults.distinctBy { it.testRelativePath.ifBlank { it.filenameTest } }
        val uniqueAsli = uniqueTests.count { it.actualLabel == VerificationVerdict.ASLI }
        val uniquePalsu = uniqueTests.count { it.actualLabel == VerificationVerdict.PALSU }

        val allMetrics = computeMetrics("Semua Pasangan", pairResults)
        val sameSampleMetrics = computeMetrics(
            "Nomor Sampel Sama",
            pairResults.filter { it.isSameSampleNumber }
        )
        val diffSampleMetrics = computeMetrics(
            "Nomor Sampel Berbeda",
            pairResults.filter { !it.isSameSampleNumber }
        )

        val perOwner = pairResults
            .groupBy { it.ownerId }
            .toSortedMap()
            .map { (ownerId, ownerResults) ->
                val ok = ownerResults.filter { !it.isProcessingFailed }
                val correct = ok.count { it.isCorrect }
                val acc = if (ok.isNotEmpty()) (correct.toDouble() / ok.size.toDouble()) * 100.0 else 0.0
                OwnerEvaluationSummary(
                    ownerId = ownerId,
                    totalPairs = ownerResults.size,
                    failedPairs = ownerResults.size - ok.size,
                    uniqueTestImagesCount = ownerResults.map { it.testRelativePath.ifBlank { it.filenameTest } }.toSet().size,
                    correctCount = correct,
                    accuracyPercent = round2(acc),
                    predictedAsliCount = ok.count { it.predictedLabel == VerificationVerdict.ASLI },
                    predictedPalsuCount = ok.count { it.predictedLabel == VerificationVerdict.PALSU },
                    predictedSuspiciousCount = ok.count { it.predictedLabel == VerificationVerdict.MENCURIGAKAN }
                )
            }

        val perTestImage = pairResults
            .groupBy { it.testRelativePath.ifBlank { it.filenameTest } }
            .values
            .sortedWith(
                compareBy<List<EvaluationPairResult>> { it.first().ownerId }
                    .thenBy { it.first().testSampleNumber }
                    .thenBy { it.first().testRelativePath }
                    .thenBy { it.first().filenameTest }
            )
            .map { group ->
                val first = group.first()
                val ok = group.filter { !it.isProcessingFailed }
                val predAsli = ok.count { it.predictedLabel == VerificationVerdict.ASLI }
                val predPalsu = ok.count { it.predictedLabel == VerificationVerdict.PALSU }
                val predSusp = ok.count { it.predictedLabel == VerificationVerdict.MENCURIGAKAN }
                val avgScore = if (ok.isNotEmpty()) (ok.sumOf { it.similarityScore.toDouble() } / ok.size).toFloat() else 0f
                val majority = when {
                    ok.isEmpty() -> VerificationVerdict.MENCURIGAKAN
                    predAsli > predPalsu && predAsli >= predSusp -> VerificationVerdict.ASLI
                    predPalsu > predAsli && predPalsu >= predSusp -> VerificationVerdict.PALSU
                    else -> VerificationVerdict.MENCURIGAKAN
                }
                val correctPairs = ok.count { it.isCorrect }
                TestImageSummary(
                    filenameTest = first.filenameTest,
                    ownerId = first.ownerId,
                    sampleNumber = first.testSampleNumber,
                    actualLabel = first.actualLabel,
                    referencePairCount = group.size,
                    successfulPairCount = ok.size,
                    failedPairCount = group.size - ok.size,
                    avgSimilarityScore = ((avgScore * 10f).toInt() / 10f),
                    predictedAsliCount = predAsli,
                    predictedPalsuCount = predPalsu,
                    predictedSuspiciousCount = predSusp,
                    majorityPredictedLabel = majority,
                    correctPairCount = correctPairs,
                    isMajorityCorrect = ok.isNotEmpty() && majority == first.actualLabel
                )
            }

        return BiometricEvaluationReport(
            datasetSourceDescription = datasetSourceDescription,
            uniqueTestImagesCount = uniqueTests.size,
            uniqueTestAsliCount = uniqueAsli,
            uniqueTestPalsuCount = uniquePalsu,
            uniqueReferenceImagesCount = uniqueReferenceImagesCount,
            totalPairsExpected = totalPairsExpected,
            allPairsMetrics = allMetrics,
            sameSamplePairsMetrics = sameSampleMetrics,
            differentSamplePairsMetrics = diffSampleMetrics,
            perOwnerSummaries = perOwner,
            perTestImageSummaries = perTestImage,
            pairResults = pairResults,
            failedImageNotes = failedNotes,
            durationMs = durationMs
        )
    }

    fun exportResultsToCsv(results: List<EvaluationPairResult>): String {
        val sb = StringBuilder()
        sb.appendLine(
            "filename_test,filename_reference,owner_id,actual_label,predicted_label," +
                "similarity_score,structural_similarity,stroke_direction_similarity," +
                "aspect_proportion_match,pixel_density_consistency,stroke_continuity," +
                "slope_similarity,is_correct,quality_note"
        )
        for (r in results) {
            sb.append(csvEscape(r.filenameTest)).append(',')
            sb.append(csvEscape(r.filenameReference)).append(',')
            sb.append(r.ownerId).append(',')
            sb.append(verdictLabelForCsv(r.actualLabel)).append(',')
            sb.append(if (r.isProcessingFailed) "GAGAL_PROSES" else verdictLabelForCsv(r.predictedLabel)).append(',')
            sb.append(String.format(Locale.US, "%.2f", r.similarityScore)).append(',')
            sb.append(String.format(Locale.US, "%.2f", r.structuralSimilarity)).append(',')
            sb.append(String.format(Locale.US, "%.2f", r.strokeDirectionSimilarity)).append(',')
            sb.append(String.format(Locale.US, "%.2f", r.aspectProportionMatch)).append(',')
            sb.append(String.format(Locale.US, "%.2f", r.pixelDensityConsistency)).append(',')
            sb.append(String.format(Locale.US, "%.2f", r.strokeContinuity)).append(',')
            sb.append(String.format(Locale.US, "%.2f", r.slopeSimilarity)).append(',')
            sb.append(r.isCorrect).append(',')
            sb.appendLine(csvEscape(r.qualityNote))
        }
        return sb.toString()
    }

    fun verdictLabelForCsv(verdict: VerificationVerdict): String = when (verdict) {
        VerificationVerdict.ASLI -> "ASLI"
        VerificationVerdict.PALSU -> "PALSU"
        VerificationVerdict.MENCURIGAKAN -> "MENCURIGAKAN"
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = ArrayList<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    private fun round2(value: Double): Double = kotlin.math.round(value * 100.0) / 100.0
}
