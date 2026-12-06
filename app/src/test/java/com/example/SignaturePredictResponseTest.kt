package com.example

import com.example.data.model.VerificationVerdict
import com.example.data.network.SignatureApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignaturePredictResponseTest {

    private val client = SignatureApiClient()

    @Test
    fun parseFastApiResponse_palsuProbability044And9956_parsedCorrectly() {
        val json = """
            {
              "status": "success",
              "prediction": "Palsu",
              "original_label": "palsu",
              "asli_probability": 0.44,
              "palsu_probability": 99.56,
              "filename": "forgeries_1_6.png",
              "total_features": 80
            }
        """.trimIndent()

        val outcome = client.parseFastApiResponse(json, "fallback.png")
        assertTrue(outcome is SignatureApiClient.ParseOutcome.Valid)
        val result = (outcome as SignatureApiClient.ParseOutcome.Valid).result

        assertEquals("success", result.status)
        assertEquals("Palsu", result.prediction)
        assertEquals("palsu", result.originalLabel)
        assertEquals(VerificationVerdict.PALSU, result.verdict)
        assertEquals(0.44, result.asliProbability ?: -1.0, 0.0001)
        assertEquals(99.56, result.palsuProbability ?: -1.0, 0.0001)
        assertEquals("forgeries_1_6.png", result.filename)
        assertEquals(80, result.totalFeatures)
    }

    @Test
    fun parseFastApiResponse_asliWithDifferentProbabilities_parsedCorrectly() {
        val json = """
            {
              "status": "success",
              "prediction": "Asli",
              "original_label": "asli",
              "asli_probability": 91.25,
              "palsu_probability": 8.75,
              "filename": "original_12_3.png",
              "total_features": 80
            }
        """.trimIndent()

        val outcome = client.parseFastApiResponse(json, "fallback.png")
        assertTrue(outcome is SignatureApiClient.ParseOutcome.Valid)
        val result = (outcome as SignatureApiClient.ParseOutcome.Valid).result

        assertEquals("success", result.status)
        assertEquals("Asli", result.prediction)
        assertEquals("asli", result.originalLabel)
        assertEquals(VerificationVerdict.ASLI, result.verdict)
        assertEquals(91.25, result.asliProbability ?: -1.0, 0.0001)
        assertEquals(8.75, result.palsuProbability ?: -1.0, 0.0001)
        assertEquals("original_12_3.png", result.filename)
        assertEquals(80, result.totalFeatures)
    }

    @Test
    fun parseFastApiResponse_withoutProbabilities_remainNullInsteadOfZero() {
        val json = """
            {
              "status": "success",
              "prediction": "Asli",
              "original_label": "asli",
              "filename": "genuine_1_1.png",
              "total_features": 80
            }
        """.trimIndent()

        val outcome = client.parseFastApiResponse(json, "fallback.png")
        assertTrue(outcome is SignatureApiClient.ParseOutcome.Valid)
        val result = (outcome as SignatureApiClient.ParseOutcome.Valid).result

        assertEquals(VerificationVerdict.ASLI, result.verdict)
        assertNull(result.asliProbability)
        assertNull(result.palsuProbability)
    }

    @Test
    fun parseFastApiResponse_outOfRangeProbabilities_sanitizedToNull() {
        val json = """
            {
              "status": "success",
              "prediction": "Palsu",
              "original_label": "palsu",
              "asli_probability": -5.0,
              "palsu_probability": 120.5,
              "filename": "invalid_prob.png",
              "total_features": 80
            }
        """.trimIndent()

        val outcome = client.parseFastApiResponse(json, "fallback.png")
        assertTrue(outcome is SignatureApiClient.ParseOutcome.Valid)
        val result = (outcome as SignatureApiClient.ParseOutcome.Valid).result

        assertEquals(VerificationVerdict.PALSU, result.verdict)
        assertNull(result.asliProbability)
        assertNull(result.palsuProbability)
    }

    @Test
    fun parseFastApiResponse_totalFeaturesNot80_returnsInvalid() {
        val badFeaturesJson = """
            {
              "status": "success",
              "prediction": "Asli",
              "original_label": "asli",
              "asli_probability": 85.0,
              "palsu_probability": 15.0,
              "filename": "sample.png",
              "total_features": 64
            }
        """.trimIndent()

        val outcome = client.parseFastApiResponse(badFeaturesJson, "fallback.png")
        assertTrue(outcome is SignatureApiClient.ParseOutcome.Invalid)
    }

    @Test
    fun parseFastApiResponse_statusNotSuccess_returnsInvalid() {
        val badStatusJson = """
            {
              "status": "error",
              "prediction": "Asli",
              "original_label": "asli",
              "asli_probability": 85.0,
              "palsu_probability": 15.0,
              "filename": "sample.png",
              "total_features": 80
            }
        """.trimIndent()

        val outcome = client.parseFastApiResponse(badStatusJson, "fallback.png")
        assertTrue(outcome is SignatureApiClient.ParseOutcome.Invalid)
    }
}
