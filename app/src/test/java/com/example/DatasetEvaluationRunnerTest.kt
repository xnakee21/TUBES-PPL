package com.example

import com.example.data.engine.SignatureBiometricEngine
import com.example.data.evaluation.BiometricEvaluationCalculator
import com.example.data.evaluation.BiometricEvaluationReport
import com.example.data.evaluation.EvaluationPair
import com.example.data.evaluation.EvaluationPairResult
import com.example.data.evaluation.ParsedSignatureFile
import com.example.data.model.VerificationVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO

/**
 * Runner JUnit terpisah untuk mengevaluasi SignatureBiometricEngine pada dataset_split/.
 *
 * Cara menjalankan dengan dataset lokal:
 *   gradle :app:testDebugUnitTest --tests "com.example.DatasetEvaluationRunnerTest.runDatasetEvaluationIfAvailable" -Ddataset.dir=/path/ke/dataset_split
 * atau letakkan folder `dataset_split/` di root proyek (`./dataset_split/`).
 */
class DatasetEvaluationRunnerTest {

    companion object {
        private const val MAX_ARGB_CACHE_SIZE = 32
        const val EXPECTED_UNIQUE_TEST_IMAGES = 48
        const val EXPECTED_UNIQUE_TRAIN_REFS = 190
        const val EXPECTED_TOTAL_PAIRS = 884
    }

    private data class FolderScanResult(
        val parsedImages: List<ParsedSignatureFile>,
        val unparsedImageFiles: List<File>,
        val ignoredNonImageFiles: List<File>
    )

    private data class PairLoadResult(
        val pairs: List<EvaluationPair>,
        val sourceMode: String,
        val csvManifestPath: String?
    )

    @Test
    fun runDatasetEvaluationIfAvailable() {
        val datasetDir = resolveDatasetDirectoryOrFailOnInvalidExplicitParam()
        assumeTrue(
            "Dataset evaluasi (dataset_split/) belum tersedia di workspace; melewati runner evaluasi otomatis. " +
                "Salin folder dataset_split ke root proyek atau jalankan dengan -Ddataset.dir=/path/ke/dataset_split.",
            datasetDir != null
        )

        val csvOutputFile = resolveCsvOutputFile()
        val report = executeStrictDatasetEvaluation(
            root = datasetDir!!,
            csvOutputFile = csvOutputFile
        )

        println("=== HASIL EVALUASI ALGORITMA BIOMETRIK ===")
        println("Sumber Dataset: ${report.datasetSourceDescription}")
        println("Gambar Test Unik: ${report.uniqueTestImagesCount} (ASLI=${report.uniqueTestAsliCount}, PALSU=${report.uniqueTestPalsuCount})")
        println("Referensi Train Asli: ${report.uniqueReferenceImagesCount}")
        println("Total Pasangan Diuji: ${report.allPairsMetrics.totalPairsEvaluated}")
        printSubset("1. Semua Pasangan", report.allPairsMetrics)
        printSubset("2. Nomor Sampel Sama", report.sameSamplePairsMetrics)
        printSubset("3. Nomor Sampel Berbeda", report.differentSamplePairsMetrics)
        println("File CSV ditulis ke: ${csvOutputFile.absolutePath}")
    }

    private fun executeStrictDatasetEvaluation(
        root: File,
        csvOutputFile: File,
        expectedTestCount: Int = EXPECTED_UNIQUE_TEST_IMAGES,
        expectedRefCount: Int = EXPECTED_UNIQUE_TRAIN_REFS,
        expectedPairCount: Int = EXPECTED_TOTAL_PAIRS
    ): BiometricEvaluationReport {
        val startMs = System.currentTimeMillis()
        val testDir = findChildDirIgnoreCase(root, "test")
            ?: throw AssertionError("Folder 'test' tidak ditemukan di dalam ${root.absolutePath}")
        val trainDir = findChildDirIgnoreCase(root, "train")
            ?: throw AssertionError("Folder 'train' tidak ditemukan di dalam ${root.absolutePath}")

        val testAsliDir = findChildDirIgnoreCase(testDir, "asli")
        val testPalsuDir = findChildDirIgnoreCase(testDir, "palsu")
        val trainAsliDir = findChildDirIgnoreCase(trainDir, "asli")

        val scanTestAsli = scanImagesDetailed(testAsliDir, VerificationVerdict.ASLI)
        val scanTestPalsu = scanImagesDetailed(testPalsuDir, VerificationVerdict.PALSU)
        val scanTrainAsli = scanImagesDetailed(trainAsliDir, VerificationVerdict.ASLI)

        val testImages = scanTestAsli.parsedImages + scanTestPalsu.parsedImages
        val trainAsli = scanTrainAsli.parsedImages

        val pairLoad = loadPairsFromManifestOrOwnerMatch(root, testImages, trainAsli)
        val pairs = sortPairsConsistently(pairLoad.pairs)

        // Validasi integritas & deduplikasi sebelum evaluasi dijalankan
        val uniqueTestKeys = testImages.map { it.identifier }.toSet()
        val uniqueRefKeys = trainAsli.map { it.identifier }.toSet()
        val distinctPairKeys = pairs.map { it.testImage.identifier to it.referenceImage.identifier }.toSet()
        val duplicatePairCount = pairs.size - distinctPairKeys.size
        val mismatchedOwnerCount = pairs.count { it.testImage.ownerId != it.referenceImage.ownerId }
        val nonGenuineRefCount = pairs.count { it.referenceImage.label != VerificationVerdict.ASLI }

        val countsValid = (uniqueTestKeys.size == expectedTestCount) &&
            (uniqueRefKeys.size == expectedRefCount) &&
            (pairs.size == expectedPairCount) &&
            (duplicatePairCount == 0) &&
            (mismatchedOwnerCount == 0) &&
            (nonGenuineRefCount == 0) &&
            scanTestAsli.unparsedImageFiles.isEmpty() &&
            scanTestPalsu.unparsedImageFiles.isEmpty() &&
            scanTrainAsli.unparsedImageFiles.isEmpty()

        if (!countsValid) {
            val discrepancyReport = buildDiscrepancyReport(
                root = root,
                scanTestAsli = scanTestAsli,
                scanTestPalsu = scanTestPalsu,
                scanTrainAsli = scanTrainAsli,
                pairLoad = pairLoad,
                pairs = pairs,
                expectedTestCount = expectedTestCount,
                expectedRefCount = expectedRefCount,
                expectedPairCount = expectedPairCount,
                duplicatePairCount = duplicatePairCount,
                mismatchedOwnerCount = mismatchedOwnerCount,
                nonGenuineRefCount = nonGenuineRefCount
            )
            println(discrepancyReport)
            throw AssertionError(discrepancyReport)
        }

        // Pre-flight check: pastikan SELURUH gambar unik terbaca & terdekode valid sebelum evaluasi dimulai
        val allUniqueFiles = (testImages + trainAsli).distinctBy { it.identifier }
        val unreadableFiles = verifyAllImagesReadable(allUniqueFiles)
        if (unreadableFiles.isNotEmpty()) {
            val errMsg = buildString {
                appendLine("=== EVALUASI DIBATALKAN: GAMBAR TIDAK DAPAT DIBACA ===")
                appendLine("Ditemukan ${unreadableFiles.size} dari ${allUniqueFiles.size} gambar yang gagal didekode sebelum evaluasi dimulai:")
                unreadableFiles.forEach { appendLine(" - $it") }
                appendLine("Dataset tidak diubah. Perbaiki/ganti file gambar yang rusak lalu jalankan ulang.")
            }
            println(errMsg)
            throw AssertionError(errMsg)
        }

        val engine = SignatureBiometricEngine()
        val argbCache = createBoundedArgbCache()
        fun loadArgb(path: String): Pair<IntArray, Pair<Int, Int>>? {
            if (argbCache.containsKey(path)) return argbCache[path]
            val loaded = runCatching {
                val img = ImageIO.read(File(path)) ?: return@runCatching null
                val w = img.width
                val h = img.height
                val rgb = img.getRGB(0, 0, w, h, null, 0, w)
                rgb to (w to h)
            }.getOrNull()
            if (loaded != null) {
                argbCache[path] = loaded
            }
            return loaded
        }

        val results = ArrayList<EvaluationPairResult>(pairs.size)
        val failedNotes = mutableListOf<String>()

        for (pair in pairs) {
            val sampleData = loadArgb(pair.testImage.identifier)
            val refData = loadArgb(pair.referenceImage.identifier)

            if (sampleData == null || refData == null) {
                val note = "Gagal membaca gambar dari disk."
                failedNotes.add("${pair.testImage.filename} vs ${pair.referenceImage.filename}: $note")
                results.add(
                    EvaluationPairResult(
                        filenameTest = pair.testImage.filename,
                        filenameReference = pair.referenceImage.filename,
                        ownerId = pair.ownerId,
                        testSampleNumber = pair.testImage.sampleNumber,
                        refSampleNumber = pair.referenceImage.sampleNumber,
                        isSameSampleNumber = pair.isSameSampleNumber,
                        actualLabel = pair.testImage.label,
                        predictedLabel = VerificationVerdict.MENCURIGAKAN,
                        similarityScore = 0f,
                        structuralSimilarity = 0f,
                        strokeDirectionSimilarity = 0f,
                        aspectProportionMatch = 0f,
                        pixelDensityConsistency = 0f,
                        strokeContinuity = 0f,
                        slopeSimilarity = 0f,
                        isCorrect = false,
                        isProcessingFailed = true,
                        qualityNote = note,
                        testRelativePath = pair.testImage.relativePath,
                        refRelativePath = pair.referenceImage.relativePath
                    )
                )
                continue
            }

            val output = engine.compareArgbBuffers(
                samplePixels = sampleData.first,
                sampleW = sampleData.second.first,
                sampleH = sampleData.second.second,
                refPixels = refData.first,
                refW = refData.second.first,
                refH = refData.second.second,
                thresholdPercent = BiometricEvaluationCalculator.DEFAULT_EVALUATION_THRESHOLD
            )

            val failed = !output.biometrics.isReadable
            if (failed) {
                failedNotes.add("${pair.testImage.filename} vs ${pair.referenceImage.filename}: ${output.biometrics.qualityNote}")
            }

            results.add(
                EvaluationPairResult(
                    filenameTest = pair.testImage.filename,
                    filenameReference = pair.referenceImage.filename,
                    ownerId = pair.ownerId,
                    testSampleNumber = pair.testImage.sampleNumber,
                    refSampleNumber = pair.referenceImage.sampleNumber,
                    isSameSampleNumber = pair.isSameSampleNumber,
                    actualLabel = pair.testImage.label,
                    predictedLabel = output.verdict,
                    similarityScore = output.biometrics.overallScore,
                    structuralSimilarity = output.biometrics.structuralSimilarity,
                    strokeDirectionSimilarity = output.biometrics.strokeDirectionSimilarity,
                    aspectProportionMatch = output.biometrics.aspectProportionMatch,
                    pixelDensityConsistency = output.biometrics.pixelDensityConsistency,
                    strokeContinuity = output.biometrics.strokeContinuity,
                    slopeSimilarity = output.biometrics.slopeSimilarity,
                    isCorrect = !failed && (output.verdict == pair.testImage.label),
                    isProcessingFailed = failed,
                    qualityNote = output.biometrics.qualityNote,
                    testRelativePath = pair.testImage.relativePath,
                    refRelativePath = pair.referenceImage.relativePath
                )
            )
        }

        val report = BiometricEvaluationCalculator.buildReport(
            datasetSourceDescription = root.absolutePath,
            totalPairsExpected = pairs.size,
            uniqueReferenceImagesCount = uniqueRefKeys.size,
            pairResults = results,
            failedNotes = failedNotes.distinct(),
            durationMs = System.currentTimeMillis() - startMs
        )

        csvOutputFile.parentFile?.mkdirs()
        csvOutputFile.writeText(BiometricEvaluationCalculator.exportResultsToCsv(report.pairResults), Charsets.UTF_8)
        return report
    }

    private fun verifyAllImagesReadable(files: List<ParsedSignatureFile>): List<String> {
        val failures = mutableListOf<String>()
        for (file in files) {
            val f = File(file.identifier)
            val ok = runCatching {
                if (!f.exists() || !f.isFile || f.length() <= 0L) return@runCatching false
                val img = ImageIO.read(f) ?: return@runCatching false
                img.width >= 16 && img.height >= 16
            }.getOrDefault(false)
            if (!ok) {
                failures.add("${file.relativePath} (${f.absolutePath})")
            }
        }
        return failures
    }

    private fun buildDiscrepancyReport(
        root: File,
        scanTestAsli: FolderScanResult,
        scanTestPalsu: FolderScanResult,
        scanTrainAsli: FolderScanResult,
        pairLoad: PairLoadResult,
        pairs: List<EvaluationPair>,
        expectedTestCount: Int,
        expectedRefCount: Int,
        expectedPairCount: Int,
        duplicatePairCount: Int,
        mismatchedOwnerCount: Int,
        nonGenuineRefCount: Int
    ): String {
        val testImages = scanTestAsli.parsedImages + scanTestPalsu.parsedImages
        val trainAsli = scanTrainAsli.parsedImages
        val testOwners = testImages.map { it.ownerId }.toSet()
        val refOwners = trainAsli.map { it.ownerId }.toSet()
        val ownersMissingRef = (testOwners - refOwners).sorted()
        val ownersMissingTest = (refOwners - testOwners).sorted()

        return buildString {
            appendLine("=== EVALUASI DIBATALKAN: KETIDAKSESUAIAN JUMLAH DATASET / PASANGAN ===")
            appendLine("Lokasi dataset: ${root.absolutePath}")
            appendLine("Mode pencocokan pasangan: ${pairLoad.sourceMode}" + (pairLoad.csvManifestPath?.let { " ($it)" } ?: ""))
            appendLine("Perbandingan Aktual vs Ekspektasi:")
            appendLine(" - test/asli  : ${scanTestAsli.parsedImages.size} gambar terbaca (eksp. 24)")
            appendLine(" - test/palsu : ${scanTestPalsu.parsedImages.size} gambar terbaca (eksp. 24)")
            appendLine(" - Total test unik  : ${testImages.distinctBy { it.identifier }.size} (eksp. $expectedTestCount)")
            appendLine(" - train/asli (ref) : ${trainAsli.distinctBy { it.identifier }.size} (eksp. $expectedRefCount)")
            appendLine(" - Pasangan terbentuk: ${pairs.size} (eksp. $expectedPairCount, selisih=${pairs.size - expectedPairCount})")
            appendLine(" - Pasangan duplikat : $duplicatePairCount")
            if (mismatchedOwnerCount > 0) appendLine(" - Pasangan beda owner_id: $mismatchedOwnerCount")
            if (nonGenuineRefCount > 0) appendLine(" - Referensi non-ASLI: $nonGenuineRefCount")

            if (scanTestAsli.unparsedImageFiles.isNotEmpty() || scanTestPalsu.unparsedImageFiles.isNotEmpty() || scanTrainAsli.unparsedImageFiles.isNotEmpty()) {
                appendLine("Gambar dengan nama file gagal di-parse (owner_id/sample_id tidak terbaca):")
                scanTestAsli.unparsedImageFiles.forEach { appendLine(" - [test/asli] ${it.name}") }
                scanTestPalsu.unparsedImageFiles.forEach { appendLine(" - [test/palsu] ${it.name}") }
                scanTrainAsli.unparsedImageFiles.forEach { appendLine(" - [train/asli] ${it.name}") }
            }

            val allIgnored = scanTestAsli.ignoredNonImageFiles + scanTestPalsu.ignoredNonImageFiles + scanTrainAsli.ignoredNonImageFiles
            if (allIgnored.isNotEmpty()) {
                appendLine("File non-gambar yang diabaikan (${allIgnored.size}): ${allIgnored.take(10).joinToString { it.name }}")
            }

            if (ownersMissingRef.isNotEmpty()) {
                appendLine("Owner ID di test tanpa referensi di train/asli: $ownersMissingRef")
            }
            if (ownersMissingTest.isNotEmpty()) {
                appendLine("Owner ID di train/asli tanpa gambar di test: $ownersMissingTest")
            }

            val allOwners = (testOwners + refOwners).sorted()
            appendLine("Rincian per owner_id (${allOwners.size} pemilik):")
            val pairsByOwner = pairs.groupBy { it.ownerId }
            val testAsliByOwner = scanTestAsli.parsedImages.groupBy { it.ownerId }
            val testPalsuByOwner = scanTestPalsu.parsedImages.groupBy { it.ownerId }
            val refByOwner = trainAsli.groupBy { it.ownerId }
            for (owner in allOwners) {
                val ta = testAsliByOwner[owner]?.size ?: 0
                val tp = testPalsuByOwner[owner]?.size ?: 0
                val tr = refByOwner[owner]?.size ?: 0
                val pr = pairsByOwner[owner]?.size ?: 0
                appendLine(" - owner_id=$owner: test_asli=$ta, test_palsu=$tp, train_asli=$tr -> pasangan=$pr")
            }
            appendLine("Evaluasi tidak dijalankan dan file dataset tidak diubah.")
        }
    }

    @Test
    fun gradleBuildForwardsRootDirAndCsvOutputProperties() {
        val rootDirProp = System.getProperty("project.rootDir")
        val csvOutProp = System.getProperty("eval.csv.output")
        assertNotNull("app/build.gradle.kts harus meneruskan systemProperty 'project.rootDir'", rootDirProp)
        assertNotNull("app/build.gradle.kts harus meneruskan systemProperty 'eval.csv.output'", csvOutProp)
        val csvFile = resolveCsvOutputFile()
        val normalized = csvFile.invariantSeparatorsPath
        assertTrue(
            "Output CSV harus berada di app/build/reports/biometric_evaluation/hasil_evaluasi_biometrik.csv (aktual: $normalized)",
            normalized.endsWith("app/build/reports/biometric_evaluation/hasil_evaluasi_biometrik.csv")
        )
    }

    @Test
    fun strictPreFlight_abortsWithoutRunningOrWritingCsv_whenPairCountIsNot884() {
        val tempRoot = Files.createTempDirectory("biometric_eval_mismatch_test").toFile()
        val tempCsv = File(tempRoot, "out/hasil_evaluasi_biometrik.csv")
        try {
            val testAsli = File(tempRoot, "test/asli").apply { mkdirs() }
            val testPalsu = File(tempRoot, "test/palsu").apply { mkdirs() }
            val trainAsli = File(tempRoot, "train/asli").apply { mkdirs() }

            writeDummyPng(File(testAsli, "Genuine 1_1.png"))
            writeDummyPng(File(testPalsu, "Forged 1_2.png"))
            writeDummyPng(File(trainAsli, "Genuine 1_1.png"))
            writeDummyPng(File(trainAsli, "Genuine 1_2.png"))

            var thrown: AssertionError? = null
            try {
                executeStrictDatasetEvaluation(
                    root = tempRoot,
                    csvOutputFile = tempCsv
                )
            } catch (err: AssertionError) {
                thrown = err
            }

            assertNotNull("Harus membatalkan evaluasi ketika jumlah pasangan != 884", thrown)
            val msg = thrown!!.message.orEmpty()
            assertTrue(msg.contains("KETIDAKSESUAIAN JUMLAH DATASET"))
            assertTrue(msg.contains("eksp. 884"))
            assertTrue(msg.contains("owner_id=1"))
            assertFalse("CSV tidak boleh ditulis jika jumlah pasangan tidak sesuai", tempCsv.exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun strictPreFlight_abortsBeforeEvaluation_whenImageFileIsCorruptOrUnreadable() {
        val tempRoot = Files.createTempDirectory("biometric_eval_corrupt_test").toFile()
        val tempCsv = File(tempRoot, "out/hasil_evaluasi_biometrik.csv")
        try {
            val testAsli = File(tempRoot, "test/asli").apply { mkdirs() }
            val testPalsu = File(tempRoot, "test/palsu").apply { mkdirs() }
            val trainAsli = File(tempRoot, "train/asli").apply { mkdirs() }

            writeDummyPng(File(testAsli, "Genuine 1_1.png"))
            // File corrupt (bukan PNG valid)
            File(testPalsu, "Forged 1_2.png").writeText("CORRUPT_IMAGE_BYTES")
            writeDummyPng(File(trainAsli, "Genuine 1_1.png"))

            var thrown: AssertionError? = null
            try {
                executeStrictDatasetEvaluation(
                    root = tempRoot,
                    csvOutputFile = tempCsv,
                    expectedTestCount = 2,
                    expectedRefCount = 1,
                    expectedPairCount = 2
                )
            } catch (err: AssertionError) {
                thrown = err
            }

            assertNotNull("Harus menggagalkan pre-flight saat ada gambar rusak", thrown)
            assertTrue(thrown!!.message.orEmpty().contains("GAMBAR TIDAK DAPAT DIBACA"))
            assertTrue(thrown.message.orEmpty().contains("Forged 1_2.png"))
            assertFalse("CSV tidak boleh dibuat jika pre-flight pembacaan gambar gagal", tempCsv.exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun resolveDatasetDirectory_supportsDatasetDirFromRootOrExplicitPath() {
        val tempRoot = Files.createTempDirectory("biometric_eval_root_resolve").toFile()
        try {
            val nestedSplit = File(tempRoot, "dataset_split").apply { mkdirs() }
            File(nestedSplit, "test/asli").mkdirs()
            File(nestedSplit, "test/palsu").mkdirs()
            File(nestedSplit, "train/asli").mkdirs()

            val resolved = resolveDatasetCandidate(nestedSplit)
            assertNotNull(resolved)
            assertEquals(nestedSplit.canonicalPath, resolved!!.canonicalPath)

            // Juga mendukung penunjuk parent folder yang berisi dataset_split/
            val resolvedFromParent = resolveDatasetCandidate(tempRoot)
            assertNotNull(resolvedFromParent)
            assertEquals(nestedSplit.canonicalPath, resolvedFromParent!!.canonicalPath)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun collectImagesAndManifest_supportsSubfoldersFiltersNonImagesAndSkipsFeatureCsv() {
        val tempRoot = Files.createTempDirectory("biometric_eval_subfolder_test").toFile()
        try {
            val testAsliSub = File(tempRoot, "test/asli/owner_1").apply { mkdirs() }
            val testPalsuSub = File(tempRoot, "test/palsu/owner_1").apply { mkdirs() }
            val trainAsliSub = File(tempRoot, "train/asli/owner_1").apply { mkdirs() }
            val manifestSub = File(tempRoot, "manifests/nested").apply { mkdirs() }

            writeDummyPng(File(testAsliSub, "Genuine 1_1.png"))
            writeDummyPng(File(testPalsuSub, "Forged 1_2.png"))
            writeDummyPng(File(trainAsliSub, "Genuine 1_1.png"))
            // Non-image files with numeric pairs must be ignored
            File(testAsliSub, "catatan_1_1.txt").writeText("bukan gambar")
            File(trainAsliSub, "metadata_1_2.json").writeText("{}")

            // Feature CSV must NEVER be interpreted as a pair manifest
            File(tempRoot, "signature_features.csv").writeText(
                "filename,label,glcm_contrast,total_features\nGenuine 1_1.png,asli,0.2,80\n",
                Charsets.UTF_8
            )

            // Valid manifest in nested subfolder with UTF-8 BOM and duplicate row
            File(manifestSub, "daftar_pasangan.csv").writeText(
                "\uFEFFfile_test,file_ref\n" +
                    "owner_1/Genuine 1_1.png,owner_1/Genuine 1_1.png\n" +
                    "owner_1/Genuine 1_1.png,owner_1/Genuine 1_1.png\n" +
                    "owner_1/Forged 1_2.png,owner_1/Genuine 1_1.png\n",
                Charsets.UTF_8
            )

            val testAsli = collectImages(File(tempRoot, "test/asli"), VerificationVerdict.ASLI)
            val testPalsu = collectImages(File(tempRoot, "test/palsu"), VerificationVerdict.PALSU)
            val trainAsli = collectImages(File(tempRoot, "train/asli"), VerificationVerdict.ASLI)

            assertEquals(1, testAsli.size)
            assertEquals("owner_1/Genuine 1_1.png", testAsli.first().relativePath)
            assertEquals(1, testPalsu.size)
            assertEquals("owner_1/Forged 1_2.png", testPalsu.first().relativePath)
            assertEquals(1, trainAsli.size)

            val pairLoad = loadPairsFromManifestOrOwnerMatch(tempRoot, testAsli + testPalsu, trainAsli)
            val pairs = sortPairsConsistently(pairLoad.pairs)
            assertEquals(2, pairs.size)
            assertTrue(pairs.all { it.ownerId == 1 })
            assertEquals(VerificationVerdict.ASLI, pairs[0].testImage.label)
            assertEquals(VerificationVerdict.PALSU, pairs[1].testImage.label)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    private fun writeDummyPng(target: File) {
        val img = BufferedImage(48, 32, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, 48, 32)
        g.color = Color.BLACK
        g.drawLine(6, 20, 40, 10)
        g.dispose()
        ImageIO.write(img, "png", target)
    }

    private fun createBoundedArgbCache(): MutableMap<String, Pair<IntArray, Pair<Int, Int>>> {
        return object : LinkedHashMap<String, Pair<IntArray, Pair<Int, Int>>>(MAX_ARGB_CACHE_SIZE + 8, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<IntArray, Pair<Int, Int>>>?): Boolean {
                return size > MAX_ARGB_CACHE_SIZE
            }
        }
    }

    private fun sortPairsConsistently(pairs: List<EvaluationPair>): List<EvaluationPair> {
        return pairs.sortedWith(
            compareBy<EvaluationPair> { it.ownerId }
                .thenBy { if (it.testImage.label == VerificationVerdict.ASLI) 0 else 1 }
                .thenBy { it.testImage.relativePath.lowercase(Locale.US) }
                .thenBy { it.testImage.filename.lowercase(Locale.US) }
                .thenBy { it.referenceImage.relativePath.lowercase(Locale.US) }
                .thenBy { it.referenceImage.filename.lowercase(Locale.US) }
        )
    }

    private fun printSubset(title: String, m: com.example.data.evaluation.EvaluationMetricsSummary) {
        val cm = m.confusionMatrix
        println(
            String.format(
                Locale.US,
                "[$title] pasangan=%d sukses=%d gagal=%d | Acc=%.2f%% Prec=%.2f%% Rec=%.2f%% F1=%.2f%% | Pred(ASLI=%d, PALSU=%d, MENCURIGAKAN=%d) | CM(TP=%d, FN=%d, SuspAsli=%d, FP=%d, TN=%d, SuspPalsu=%d)",
                m.totalPairsEvaluated, m.successfulPairsCount, m.failedPairsCount,
                m.accuracyPercent, m.precisionPercent, m.recallPercent, m.f1ScorePercent,
                cm.predictedAsliCount, cm.predictedPalsuCount, cm.predictedSuspiciousCount,
                cm.truePositive, cm.falseNegative, cm.suspiciousOnAsli,
                cm.falsePositive, cm.trueNegative, cm.suspiciousOnPalsu
            )
        )
    }

    private fun resolveCsvOutputFile(): File {
        val propPath = System.getProperty("eval.csv.output")?.trim().orEmpty()
        if (propPath.isNotEmpty()) return File(propPath)
        val appDir = File("app")
        return if (appDir.isDirectory) {
            File(appDir, "build/reports/biometric_evaluation/hasil_evaluasi_biometrik.csv")
        } else {
            File("build/reports/biometric_evaluation/hasil_evaluasi_biometrik.csv")
        }
    }

    private fun resolveDatasetDirectoryOrFailOnInvalidExplicitParam(): File? {
        val sysProp = System.getProperty("dataset.dir")?.trim().orEmpty()
        val projectRootProp = System.getProperty("project.rootDir")?.trim().orEmpty()
        if (sysProp.isNotEmpty()) {
            val explicitCandidates = buildList {
                add(File(sysProp))
                if (projectRootProp.isNotEmpty() && !File(sysProp).isAbsolute) {
                    add(File(projectRootProp, sysProp))
                }
            }
            for (cand in explicitCandidates) {
                resolveDatasetCandidate(cand)?.let { return it }
            }
            fail(
                "Parameter -Ddataset.dir='$sysProp' diberikan, namun tidak ditemukan struktur dataset valid (folder 'test' dan 'train'). " +
                    "Path yang diperiksa: ${explicitCandidates.joinToString { it.absolutePath }}"
            )
        }

        val envVar = System.getenv("SIGNATURE_DATASET_DIR")?.trim().orEmpty()
        val candidates = buildList {
            if (envVar.isNotEmpty()) add(File(envVar))
            if (projectRootProp.isNotEmpty()) {
                add(File(projectRootProp, "dataset_split"))
            }
            add(File("dataset_split"))
            add(File("../dataset_split"))
            add(File("app/dataset_split"))
            add(File("src/main/assets/dataset_split"))
            add(File("src/test/resources/dataset_split"))
        }
        return candidates.firstNotNullOfOrNull { resolveDatasetCandidate(it) }
    }

    private fun resolveDatasetCandidate(dir: File): File? {
        if (!dir.exists() || !dir.isDirectory) return null
        if (findChildDirIgnoreCase(dir, "test") != null && findChildDirIgnoreCase(dir, "train") != null) {
            return dir
        }
        val nested = findChildDirIgnoreCase(dir, "dataset_split")
        if (nested != null && findChildDirIgnoreCase(nested, "test") != null && findChildDirIgnoreCase(nested, "train") != null) {
            return nested
        }
        return null
    }

    private fun findChildDirIgnoreCase(parent: File, targetName: String): File? {
        val direct = File(parent, targetName)
        if (direct.exists() && direct.isDirectory) return direct
        return parent.listFiles()?.firstOrNull {
            it.isDirectory && it.name.equals(targetName, ignoreCase = true)
        }
    }

    private fun scanImagesDetailed(dir: File?, hintLabel: VerificationVerdict): FolderScanResult {
        if (dir == null || !dir.exists() || !dir.isDirectory) {
            return FolderScanResult(emptyList(), emptyList(), emptyList())
        }
        val parsed = ArrayList<ParsedSignatureFile>()
        val unparsed = ArrayList<File>()
        val ignored = ArrayList<File>()

        dir.walkTopDown()
            .filter { it.isFile }
            .sortedBy { it.relativeTo(dir).invariantSeparatorsPath.lowercase(Locale.US) }
            .forEach { file ->
                if (!BiometricEvaluationCalculator.isSupportedImageFilename(file.name)) {
                    ignored.add(file)
                } else {
                    val relPath = file.relativeTo(dir).invariantSeparatorsPath
                    val parsedFile = BiometricEvaluationCalculator.parseSignatureFilename(
                        filename = file.name,
                        identifier = file.absolutePath,
                        folderHintLabel = hintLabel,
                        relativePath = relPath
                    )
                    if (parsedFile != null) {
                        parsed.add(parsedFile)
                    } else {
                        unparsed.add(file)
                    }
                }
            }
        return FolderScanResult(parsed, unparsed, ignored)
    }

    private fun collectImages(dir: File, hintLabel: VerificationVerdict): List<ParsedSignatureFile> {
        return scanImagesDetailed(dir, hintLabel).parsedImages
    }

    private fun loadPairsFromManifestOrOwnerMatch(
        root: File,
        testImages: List<ParsedSignatureFile>,
        trainAsli: List<ParsedSignatureFile>
    ): PairLoadResult {
        val csvFiles = root.walkTopDown()
            .maxDepth(4)
            .filter {
                it.isFile &&
                    it.name.endsWith(".csv", ignoreCase = true) &&
                    !BiometricEvaluationCalculator.isFeatureCsvFilename(it.name)
            }
            .sortedWith(
                compareBy<File> { it.relativeTo(root).invariantSeparatorsPath.count { ch -> ch == '/' } }
                    .thenBy { it.relativeTo(root).invariantSeparatorsPath.lowercase(Locale.US) }
            )
            .toList()
        for (csv in csvFiles) {
            val parsed = BiometricEvaluationCalculator.parsePairsFromCsv(
                csvContent = csv.readText(Charsets.UTF_8),
                testImages = testImages,
                referenceImages = trainAsli,
                csvFilename = csv.name
            )
            if (parsed.isNotEmpty()) {
                return PairLoadResult(
                    pairs = parsed,
                    sourceMode = "Manifest CSV",
                    csvManifestPath = csv.relativeTo(root).invariantSeparatorsPath
                )
            }
        }
        return PairLoadResult(
            pairs = BiometricEvaluationCalculator.buildOwnerMatchedPairs(testImages, trainAsli),
            sourceMode = "Pencocokan Otomatis Berdasarkan owner_id",
            csvManifestPath = null
        )
    }
}

