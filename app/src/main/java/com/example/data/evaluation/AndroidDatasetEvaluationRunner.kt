package com.example.data.evaluation

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.util.LruCache
import androidx.core.content.FileProvider
import com.example.data.engine.SignatureBiometricEngine
import com.example.data.model.VerificationVerdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext

data class DiscoveredDataset(
    val sourceDescription: String,
    val testImages: List<ParsedSignatureFile>,
    val referenceImages: List<ParsedSignatureFile>,
    val pairs: List<EvaluationPair>,
    val sourceKind: SourceKind,
    val treeUri: Uri? = null
) {
    enum class SourceKind {
        SAF_TREE_URI,
        LOCAL_FILE_DIR,
        APP_ASSETS
    }
}

sealed class DatasetDiscoveryResult {
    data class Found(val dataset: DiscoveredDataset) : DatasetDiscoveryResult()
    data class NotFound(val checkedLocations: List<String>) : DatasetDiscoveryResult()
}

class AndroidDatasetEvaluationRunner(
    private val context: Context,
    private val engine: SignatureBiometricEngine = SignatureBiometricEngine()
) {

    suspend fun discoverDataset(selectedTreeUri: Uri? = null): DatasetDiscoveryResult =
        withContext(Dispatchers.IO) {
            val checked = mutableListOf<String>()

            if (selectedTreeUri != null) {
                val safDataset = discoverFromTreeUri(selectedTreeUri)
                if (safDataset != null) {
                    return@withContext DatasetDiscoveryResult.Found(safDataset)
                }
                checked.add("Folder pilihan pengguna ($selectedTreeUri) — tidak ditemukan struktur test/asli, test/palsu, & train/asli")
            }

            val extDir = context.getExternalFilesDir(null)?.let { File(it, "dataset_split") }
            if (extDir != null) {
                checked.add(extDir.absolutePath)
                if (extDir.exists() && extDir.isDirectory) {
                    val fileDataset = discoverFromDirectory(extDir)
                    if (fileDataset != null) {
                        return@withContext DatasetDiscoveryResult.Found(fileDataset)
                    }
                }
            }

            val internalDir = File(context.filesDir, "dataset_split")
            checked.add(internalDir.absolutePath)
            if (internalDir.exists() && internalDir.isDirectory) {
                val fileDataset = discoverFromDirectory(internalDir)
                if (fileDataset != null) {
                    return@withContext DatasetDiscoveryResult.Found(fileDataset)
                }
            }

            checked.add("assets/dataset_split")
            val assetsDataset = discoverFromAssets()
            if (assetsDataset != null) {
                return@withContext DatasetDiscoveryResult.Found(assetsDataset)
            }

            DatasetDiscoveryResult.NotFound(checked)
        }

    suspend fun runEvaluation(
        dataset: DiscoveredDataset,
        onProgress: (processed: Int, total: Int, currentFilename: String) -> Unit
    ): BiometricEvaluationReport = withContext(Dispatchers.Default) {
        val startMs = System.currentTimeMillis()
        val totalPairs = dataset.pairs.size
        val results = ArrayList<EvaluationPairResult>(totalPairs)
        val failedNotes = mutableListOf<String>()

        // Cache recent decoded bitmaps by identifier to avoid decoding the same reference/test image repeatedly
        val bitmapCache = object : LruCache<String, Bitmap>(48) {}

        fun getOrDecode(file: ParsedSignatureFile): Bitmap? {
            bitmapCache.get(file.identifier)?.let { cached ->
                if (!cached.isRecycled) return cached
            }
            val decoded = decodeBitmap(dataset, file)
            if (decoded != null) {
                bitmapCache.put(file.identifier, decoded)
            }
            return decoded
        }

        // Order deterministically by ownerId, relativePath, and filename so reference bitmaps remain hot in LRU cache
        val orderedPairs = dataset.pairs.sortedWith(
            compareBy<EvaluationPair> { it.ownerId }
                .thenBy { if (it.testImage.label == VerificationVerdict.ASLI) 0 else 1 }
                .thenBy { it.testImage.relativePath.lowercase(java.util.Locale.US) }
                .thenBy { it.testImage.filename.lowercase(java.util.Locale.US) }
                .thenBy { it.referenceImage.relativePath.lowercase(java.util.Locale.US) }
                .thenBy { it.referenceImage.filename.lowercase(java.util.Locale.US) }
        )

        for ((index, pair) in orderedPairs.withIndex()) {
            coroutineContext.ensureActive()
            onProgress(index, totalPairs, pair.testImage.filename)

            val sampleBmp = getOrDecode(pair.testImage)
            val refBmp = getOrDecode(pair.referenceImage)

            if (sampleBmp == null || refBmp == null) {
                val note = when {
                    sampleBmp == null && refBmp == null -> "Gagal mendekode gambar test dan gambar referensi."
                    sampleBmp == null -> "Gagal mendekode gambar test (${pair.testImage.filename})."
                    else -> "Gagal mendekode gambar referensi (${pair.referenceImage.filename})."
                }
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

            // Memanggil algoritma asli SignatureBiometricEngine dengan threshold default (70)
            val (verdict, biometrics, diffBmp) = engine.compareSignatures(
                sampleBitmap = sampleBmp,
                referenceBitmap = refBmp,
                thresholdPercent = BiometricEvaluationCalculator.DEFAULT_EVALUATION_THRESHOLD
            )
            diffBmp.recycle()

            val failedProcessing = !biometrics.isReadable
            if (failedProcessing) {
                val note = biometrics.qualityNote.ifBlank { "Gambar tidak terbaca oleh engine." }
                failedNotes.add("${pair.testImage.filename} vs ${pair.referenceImage.filename}: $note")
            }

            val isCorrect = !failedProcessing && (verdict == pair.testImage.label)

            results.add(
                EvaluationPairResult(
                    filenameTest = pair.testImage.filename,
                    filenameReference = pair.referenceImage.filename,
                    ownerId = pair.ownerId,
                    testSampleNumber = pair.testImage.sampleNumber,
                    refSampleNumber = pair.referenceImage.sampleNumber,
                    isSameSampleNumber = pair.isSameSampleNumber,
                    actualLabel = pair.testImage.label,
                    predictedLabel = verdict,
                    similarityScore = biometrics.overallScore,
                    structuralSimilarity = biometrics.structuralSimilarity,
                    strokeDirectionSimilarity = biometrics.strokeDirectionSimilarity,
                    aspectProportionMatch = biometrics.aspectProportionMatch,
                    pixelDensityConsistency = biometrics.pixelDensityConsistency,
                    strokeContinuity = biometrics.strokeContinuity,
                    slopeSimilarity = biometrics.slopeSimilarity,
                    isCorrect = isCorrect,
                    isProcessingFailed = failedProcessing,
                    qualityNote = biometrics.qualityNote,
                    testRelativePath = pair.testImage.relativePath,
                    refRelativePath = pair.referenceImage.relativePath
                )
            )
        }

        onProgress(totalPairs, totalPairs, "Menyusun laporan...")

        BiometricEvaluationCalculator.buildReport(
            datasetSourceDescription = dataset.sourceDescription,
            totalPairsExpected = totalPairs,
            uniqueReferenceImagesCount = dataset.referenceImages.size,
            pairResults = results,
            failedNotes = failedNotes.distinct(),
            durationMs = System.currentTimeMillis() - startMs
        )
    }

    suspend fun saveReportCsv(report: BiometricEvaluationReport): File = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "evaluations").apply { mkdirs() }
        val file = File(outDir, "evaluasi_biometrik_${System.currentTimeMillis()}.csv")
        val csvContent = BiometricEvaluationCalculator.exportResultsToCsv(report.pairResults)
        FileOutputStream(file).use { out ->
            out.write(csvContent.toByteArray(Charsets.UTF_8))
        }
        file
    }

    fun shareCsvFile(shareContext: Context, csvFile: File) {
        val uri = FileProvider.getUriForFile(
            shareContext,
            "${shareContext.packageName}.fileprovider",
            csvFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Hasil Evaluasi Algoritma Biometrik (CSV)")
            putExtra(Intent.EXTRA_TEXT, "Terlampir file CSV hasil evaluasi algoritma perbandingan tanda tangan.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Ekspor Hasil Evaluasi CSV").apply {
            if (shareContext !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        shareContext.startActivity(chooser)
    }

    private fun decodeBitmap(dataset: DiscoveredDataset, file: ParsedSignatureFile): Bitmap? {
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            when (dataset.sourceKind) {
                DiscoveredDataset.SourceKind.LOCAL_FILE_DIR -> {
                    BitmapFactory.decodeFile(file.identifier, opts)
                }
                DiscoveredDataset.SourceKind.APP_ASSETS -> {
                    context.assets.open(file.identifier).use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }
                DiscoveredDataset.SourceKind.SAF_TREE_URI -> {
                    context.contentResolver.openInputStream(Uri.parse(file.identifier))?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }
            }
        }.getOrNull()
    }

    private fun discoverFromDirectory(rootCandidate: File): DiscoveredDataset? {
        val baseDir = findDatasetBaseDir(rootCandidate) ?: return null

        val testDir = findChildDirIgnoreCase(baseDir, "test") ?: return null
        val trainDir = findChildDirIgnoreCase(baseDir, "train") ?: return null
        val testAsliDir = findChildDirIgnoreCase(testDir, "asli")
        val testPalsuDir = findChildDirIgnoreCase(testDir, "palsu")
        val trainAsliDir = findChildDirIgnoreCase(trainDir, "asli") ?: return null

        val testAsli = testAsliDir?.let { collectFilesFromDir(it, VerificationVerdict.ASLI) }.orEmpty()
        val testPalsu = testPalsuDir?.let { collectFilesFromDir(it, VerificationVerdict.PALSU) }.orEmpty()
        val trainAsli = collectFilesFromDir(trainAsliDir, VerificationVerdict.ASLI)

        val testImages = testAsli + testPalsu
        if (testImages.isEmpty() || trainAsli.isEmpty()) return null

        val csvPairs = findAndParseCsvPairsInDir(baseDir, rootCandidate, testImages, trainAsli)
        val pairs = if (csvPairs.isNotEmpty()) {
            csvPairs
        } else {
            BiometricEvaluationCalculator.buildOwnerMatchedPairs(testImages, trainAsli)
        }
        if (pairs.isEmpty()) return null

        return DiscoveredDataset(
            sourceDescription = "Direktori lokal: ${baseDir.absolutePath}",
            testImages = testImages,
            referenceImages = trainAsli,
            pairs = pairs,
            sourceKind = DiscoveredDataset.SourceKind.LOCAL_FILE_DIR
        )
    }

    private fun findDatasetBaseDir(rootCandidate: File): File? {
        val direct = rootCandidate
        if (hasTestAndTrainSubdirs(direct)) return direct
        val nestedSplit = findChildDirIgnoreCase(rootCandidate, "dataset_split")
        if (nestedSplit != null && hasTestAndTrainSubdirs(nestedSplit)) return nestedSplit

        val queue = ArrayDeque<Pair<File, Int>>()
        queue.add(rootCandidate to 0)
        while (queue.isNotEmpty()) {
            val (dir, depth) = queue.removeFirst()
            if (hasTestAndTrainSubdirs(dir)) return dir
            if (depth < 3) {
                val children = dir.listFiles()?.filter { it.isDirectory }
                    ?.sortedWith(
                        compareBy<File> { if (it.name.equals("dataset_split", ignoreCase = true)) 0 else 1 }
                            .thenBy { it.name.lowercase(java.util.Locale.US) }
                    ).orEmpty()
                for (child in children) {
                    queue.add(child to (depth + 1))
                }
            }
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

    private fun hasTestAndTrainSubdirs(dir: File): Boolean {
        return findChildDirIgnoreCase(dir, "test") != null &&
            findChildDirIgnoreCase(dir, "train") != null
    }

    private fun collectFilesFromDir(dir: File, hintLabel: VerificationVerdict): List<ParsedSignatureFile> {
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.walkTopDown()
            .filter { it.isFile && BiometricEvaluationCalculator.isSupportedImageFilename(it.name) }
            .sortedBy { it.relativeTo(dir).invariantSeparatorsPath.lowercase(java.util.Locale.US) }
            .mapNotNull { file ->
                val relPath = file.relativeTo(dir).invariantSeparatorsPath
                BiometricEvaluationCalculator.parseSignatureFilename(
                    filename = file.name,
                    identifier = file.absolutePath,
                    folderHintLabel = hintLabel,
                    relativePath = relPath
                )
            }
            .toList()
    }

    private fun findAndParseCsvPairsInDir(
        baseDir: File,
        rootCandidate: File,
        testImages: List<ParsedSignatureFile>,
        refImages: List<ParsedSignatureFile>
    ): List<EvaluationPair> {
        val searchRoots = listOf(baseDir, rootCandidate).distinctBy { it.absolutePath }
        for (searchRoot in searchRoots) {
            val csvFiles = searchRoot.walkTopDown()
                .maxDepth(4)
                .filter {
                    it.isFile &&
                        it.name.endsWith(".csv", ignoreCase = true) &&
                        !BiometricEvaluationCalculator.isFeatureCsvFilename(it.name)
                }
                .sortedWith(
                    compareBy<File> { it.relativeTo(searchRoot).invariantSeparatorsPath.count { ch -> ch == '/' } }
                        .thenBy { it.relativeTo(searchRoot).invariantSeparatorsPath.lowercase(java.util.Locale.US) }
                )
                .toList()

            for (csv in csvFiles) {
                val content = runCatching { csv.readText(Charsets.UTF_8) }.getOrNull() ?: continue
                val parsed = BiometricEvaluationCalculator.parsePairsFromCsv(
                    csvContent = content,
                    testImages = testImages,
                    referenceImages = refImages,
                    csvFilename = csv.name
                )
                if (parsed.isNotEmpty()) return parsed
            }
        }
        return emptyList()
    }

    private fun discoverFromAssets(): DiscoveredDataset? {
        val am = context.assets
        val testAsli = collectFilesFromAssets(am, "dataset_split/test/asli", VerificationVerdict.ASLI)
        val testPalsu = collectFilesFromAssets(am, "dataset_split/test/palsu", VerificationVerdict.PALSU)
        val trainAsli = collectFilesFromAssets(am, "dataset_split/train/asli", VerificationVerdict.ASLI)

        val testImages = testAsli + testPalsu
        if (testImages.isEmpty() || trainAsli.isEmpty()) return null

        val csvPairs = findAndParseCsvPairsInAssets(am, "dataset_split", testImages, trainAsli)
        val pairs = if (csvPairs.isNotEmpty()) {
            csvPairs
        } else {
            BiometricEvaluationCalculator.buildOwnerMatchedPairs(testImages, trainAsli)
        }
        if (pairs.isEmpty()) return null

        return DiscoveredDataset(
            sourceDescription = "APK Assets: assets/dataset_split",
            testImages = testImages,
            referenceImages = trainAsli,
            pairs = pairs,
            sourceKind = DiscoveredDataset.SourceKind.APP_ASSETS
        )
    }

    private fun collectFilesFromAssets(
        am: android.content.res.AssetManager,
        assetPath: String,
        hintLabel: VerificationVerdict,
        relativePrefix: String = ""
    ): List<ParsedSignatureFile> {
        val entries = runCatching { am.list(assetPath)?.sorted().orEmpty() }.getOrDefault(emptyList())
        if (entries.isEmpty()) return emptyList()

        val collected = ArrayList<ParsedSignatureFile>()
        for (name in entries) {
            val fullPath = "$assetPath/$name"
            val relPath = if (relativePrefix.isEmpty()) name else "$relativePrefix/$name"
            if (BiometricEvaluationCalculator.isSupportedImageFilename(name)) {
                BiometricEvaluationCalculator.parseSignatureFilename(
                    filename = name,
                    identifier = fullPath,
                    folderHintLabel = hintLabel,
                    relativePath = relPath
                )?.let { collected.add(it) }
            } else {
                val subEntries = runCatching { am.list(fullPath) }.getOrNull()
                if (subEntries != null && subEntries.isNotEmpty()) {
                    collected.addAll(collectFilesFromAssets(am, fullPath, hintLabel, relPath))
                }
            }
        }
        return collected
    }

    private fun findAndParseCsvPairsInAssets(
        am: android.content.res.AssetManager,
        baseAssetPath: String,
        testImages: List<ParsedSignatureFile>,
        refImages: List<ParsedSignatureFile>,
        depth: Int = 0
    ): List<EvaluationPair> {
        if (depth > 4) return emptyList()
        val entries = runCatching { am.list(baseAssetPath)?.sorted().orEmpty() }.getOrDefault(emptyList())
        val csvEntries = entries.filter {
            it.endsWith(".csv", ignoreCase = true) && !BiometricEvaluationCalculator.isFeatureCsvFilename(it)
        }
        for (name in csvEntries) {
            val text = runCatching {
                am.open("$baseAssetPath/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull() ?: continue
            val parsed = BiometricEvaluationCalculator.parsePairsFromCsv(
                csvContent = text,
                testImages = testImages,
                referenceImages = refImages,
                csvFilename = name
            )
            if (parsed.isNotEmpty()) return parsed
        }
        for (entry in entries) {
            if (entry.contains('.')) continue
            val subPath = "$baseAssetPath/$entry"
            val subEntries = runCatching { am.list(subPath) }.getOrNull()
            if (subEntries != null && subEntries.isNotEmpty()) {
                val found = findAndParseCsvPairsInAssets(am, subPath, testImages, refImages, depth + 1)
                if (found.isNotEmpty()) return found
            }
        }
        return emptyList()
    }

    private data class SafDatasetBase(
        val baseDocId: String,
        val baseName: String,
        val baseChildren: List<SafDocEntry>,
        val testDoc: SafDocEntry,
        val trainDoc: SafDocEntry
    )

    private fun findDatasetBaseInTree(treeUri: Uri, rootDocId: String, maxDepth: Int = 3): SafDatasetBase? {
        data class QueueNode(val docId: String, val name: String, val depth: Int)

        val queue = ArrayDeque<QueueNode>()
        queue.add(QueueNode(rootDocId, "dataset_split", 0))

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val children = listChildDocuments(treeUri, current.docId)
            val testDoc = children.firstOrNull { it.isDirectory && it.name.equals("test", ignoreCase = true) }
            val trainDoc = children.firstOrNull { it.isDirectory && it.name.equals("train", ignoreCase = true) }
            if (testDoc != null && trainDoc != null) {
                return SafDatasetBase(
                    baseDocId = current.docId,
                    baseName = current.name,
                    baseChildren = children,
                    testDoc = testDoc,
                    trainDoc = trainDoc
                )
            }
            if (current.depth < maxDepth) {
                val subDirs = children.filter { it.isDirectory }
                    .sortedWith(
                        compareBy<SafDocEntry> { if (it.name.equals("dataset_split", ignoreCase = true)) 0 else 1 }
                            .thenBy { it.name.lowercase(java.util.Locale.US) }
                    )
                for (sub in subDirs) {
                    queue.add(QueueNode(sub.documentId, sub.name, current.depth + 1))
                }
            }
        }
        return null
    }

    private fun discoverFromTreeUri(treeUri: Uri): DiscoveredDataset? {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val base = findDatasetBaseInTree(treeUri, rootDocId) ?: return null

        val testChildren = listChildDocuments(treeUri, base.testDoc.documentId)
        val trainChildren = listChildDocuments(treeUri, base.trainDoc.documentId)

        val testAsliDoc = testChildren.firstOrNull { it.isDirectory && it.name.equals("asli", ignoreCase = true) }
        val testPalsuDoc = testChildren.firstOrNull { it.isDirectory && it.name.equals("palsu", ignoreCase = true) }
        val trainAsliDoc = trainChildren.firstOrNull { it.isDirectory && it.name.equals("asli", ignoreCase = true) }

        val testAsli = testAsliDoc?.let { collectSafImages(treeUri, it.documentId, VerificationVerdict.ASLI) }.orEmpty()
        val testPalsu = testPalsuDoc?.let { collectSafImages(treeUri, it.documentId, VerificationVerdict.PALSU) }.orEmpty()
        val trainAsli = trainAsliDoc?.let { collectSafImages(treeUri, it.documentId, VerificationVerdict.ASLI) }.orEmpty()

        val testImages = testAsli + testPalsu
        if (testImages.isEmpty() || trainAsli.isEmpty()) return null

        val csvSearchRoots = listOf(base.baseDocId, rootDocId).distinct()
        var pairs: List<EvaluationPair> = emptyList()
        for (searchRoot in csvSearchRoots) {
            pairs = findAndParseCsvPairsInSafTree(treeUri, searchRoot, testImages, trainAsli)
            if (pairs.isNotEmpty()) break
        }
        if (pairs.isEmpty()) {
            pairs = BiometricEvaluationCalculator.buildOwnerMatchedPairs(testImages, trainAsli)
        }
        if (pairs.isEmpty()) return null

        return DiscoveredDataset(
            sourceDescription = "Folder terpilih (${base.baseName})",
            testImages = testImages,
            referenceImages = trainAsli,
            pairs = pairs,
            sourceKind = DiscoveredDataset.SourceKind.SAF_TREE_URI,
            treeUri = treeUri
        )
    }

    private fun findAndParseCsvPairsInSafTree(
        treeUri: Uri,
        rootDocId: String,
        testImages: List<ParsedSignatureFile>,
        trainAsli: List<ParsedSignatureFile>,
        maxDepth: Int = 3
    ): List<EvaluationPair> {
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(rootDocId to 0)
        while (queue.isNotEmpty()) {
            val (docId, depth) = queue.removeFirst()
            val children = listChildDocuments(treeUri, docId)
                .sortedBy { it.name.lowercase(java.util.Locale.US) }

            for (doc in children) {
                if (!doc.isDirectory &&
                    doc.name.endsWith(".csv", ignoreCase = true) &&
                    !BiometricEvaluationCalculator.isFeatureCsvFilename(doc.name)
                ) {
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, doc.documentId)
                    val content = runCatching {
                        context.contentResolver.openInputStream(docUri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                    }.getOrNull() ?: continue
                    val parsed = BiometricEvaluationCalculator.parsePairsFromCsv(
                        csvContent = content,
                        testImages = testImages,
                        referenceImages = trainAsli,
                        csvFilename = doc.name
                    )
                    if (parsed.isNotEmpty()) return parsed
                }
            }
            if (depth < maxDepth) {
                for (doc in children) {
                    if (doc.isDirectory) {
                        queue.add(doc.documentId to (depth + 1))
                    }
                }
            }
        }
        return emptyList()
    }

    private data class SafDocEntry(
        val documentId: String,
        val name: String,
        val isDirectory: Boolean
    )

    private fun listChildDocuments(treeUri: Uri, parentDocumentId: String): List<SafDocEntry> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
        val entries = mutableListOf<SafDocEntry>()
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idCol) ?: continue
                    val name = cursor.getString(nameCol) ?: continue
                    val mime = cursor.getString(mimeCol) ?: ""
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    entries.add(SafDocEntry(id, name, isDir))
                }
            }
        }
        return entries
    }

    private fun collectSafImages(
        treeUri: Uri,
        dirDocId: String,
        hintLabel: VerificationVerdict,
        relativePrefix: String = ""
    ): List<ParsedSignatureFile> {
        val children = listChildDocuments(treeUri, dirDocId)
            .sortedBy { it.name.lowercase(java.util.Locale.US) }
        val collected = ArrayList<ParsedSignatureFile>()
        for (entry in children) {
            val relPath = if (relativePrefix.isEmpty()) entry.name else "$relativePrefix/${entry.name}"
            if (entry.isDirectory) {
                collected.addAll(collectSafImages(treeUri, entry.documentId, hintLabel, relPath))
            } else if (BiometricEvaluationCalculator.isSupportedImageFilename(entry.name)) {
                val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, entry.documentId)
                BiometricEvaluationCalculator.parseSignatureFilename(
                    filename = entry.name,
                    identifier = fileUri.toString(),
                    folderHintLabel = hintLabel,
                    relativePath = relPath
                )?.let { collected.add(it) }
            }
        }
        return collected
    }
}
