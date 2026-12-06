package com.example.data.evaluation

import com.example.data.model.VerificationVerdict

data class ParsedSignatureFile(
    val filename: String,
    val label: VerificationVerdict, // ASLI or PALSU
    val ownerId: Int,
    val sampleNumber: Int,
    val identifier: String, // File path or Document URI string
    val relativePath: String = filename
)

data class EvaluationPair(
    val testImage: ParsedSignatureFile,
    val referenceImage: ParsedSignatureFile,
    val ownerId: Int,
    val isSameSampleNumber: Boolean
)

data class EvaluationPairResult(
    val filenameTest: String,
    val filenameReference: String,
    val ownerId: Int,
    val testSampleNumber: Int,
    val refSampleNumber: Int,
    val isSameSampleNumber: Boolean,
    val actualLabel: VerificationVerdict,
    val predictedLabel: VerificationVerdict,
    val similarityScore: Float,
    val structuralSimilarity: Float,
    val strokeDirectionSimilarity: Float,
    val aspectProportionMatch: Float,
    val pixelDensityConsistency: Float,
    val strokeContinuity: Float,
    val slopeSimilarity: Float,
    val isCorrect: Boolean,
    val isProcessingFailed: Boolean,
    val qualityNote: String,
    val testRelativePath: String = filenameTest,
    val refRelativePath: String = filenameReference
)

data class ConfusionMatrixStats(
    // Binary classes: ASLI = positive, PALSU = negative.
    // MENCURIGAKAN is tracked explicitly per actual class and never treated as correct.
    val truePositive: Int,
    val falseNegative: Int,
    val trueNegative: Int,
    val falsePositive: Int,
    val suspiciousOnAsli: Int,
    val suspiciousOnPalsu: Int,
    val predictedAsliCount: Int,
    val predictedPalsuCount: Int,
    val predictedSuspiciousCount: Int,
    val failedCount: Int
)

data class EvaluationMetricsSummary(
    val subsetName: String,
    val totalPairsEvaluated: Int,
    val successfulPairsCount: Int,
    val failedPairsCount: Int,
    val uniqueTestImagesCount: Int,
    val correctCount: Int,
    val accuracyPercent: Double,
    val precisionPercent: Double,
    val recallPercent: Double,
    val f1ScorePercent: Double,
    val confusionMatrix: ConfusionMatrixStats
)

data class OwnerEvaluationSummary(
    val ownerId: Int,
    val totalPairs: Int,
    val failedPairs: Int,
    val uniqueTestImagesCount: Int,
    val correctCount: Int,
    val accuracyPercent: Double,
    val predictedAsliCount: Int,
    val predictedPalsuCount: Int,
    val predictedSuspiciousCount: Int
)

data class TestImageSummary(
    val filenameTest: String,
    val ownerId: Int,
    val sampleNumber: Int,
    val actualLabel: VerificationVerdict,
    val referencePairCount: Int,
    val successfulPairCount: Int,
    val failedPairCount: Int,
    val avgSimilarityScore: Float,
    val predictedAsliCount: Int,
    val predictedPalsuCount: Int,
    val predictedSuspiciousCount: Int,
    val majorityPredictedLabel: VerificationVerdict,
    val correctPairCount: Int,
    val isMajorityCorrect: Boolean
)

data class BiometricEvaluationReport(
    val datasetSourceDescription: String,
    val uniqueTestImagesCount: Int,
    val uniqueTestAsliCount: Int,
    val uniqueTestPalsuCount: Int,
    val uniqueReferenceImagesCount: Int,
    val totalPairsExpected: Int,
    val allPairsMetrics: EvaluationMetricsSummary,
    val sameSamplePairsMetrics: EvaluationMetricsSummary,
    val differentSamplePairsMetrics: EvaluationMetricsSummary,
    val perOwnerSummaries: List<OwnerEvaluationSummary>,
    val perTestImageSummaries: List<TestImageSummary>,
    val pairResults: List<EvaluationPairResult>,
    val failedImageNotes: List<String>,
    val durationMs: Long
)
