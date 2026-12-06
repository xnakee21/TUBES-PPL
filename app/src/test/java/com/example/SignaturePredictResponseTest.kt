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
    fun parseFastApiResponse_readsAllFieldsIncludingProbabilities() {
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
    fun parseFastApiResponse_missingProbabilities_remainNullInsteadOfZero() {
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
    fun parseFastApiResponse_invalidStatusOrFeatures_returnsInvalid() {
        val badStatusJson = """
            {
              "status": "error",
              "prediction": "Asli",
              "total_features": 80
            }
        """.trimIndent()
        assertTrue(client.parseFastApiResponse(badStatusJson, "fallback.png") is SignatureApiClient.ParseOutcome.Invalid)

        val badFeaturesJson = """
            {
              "status": "success",
              "prediction": "Asli",
              "total_features": 64
            }
        """.trimIndent()
        assertTrue(client.parseFastApiResponse(badFeaturesJson, "fallback.png") is SignatureApiClient.ParseOutcome.Invalid)
    }
}
