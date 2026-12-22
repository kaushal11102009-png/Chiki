package com.chiki.apikeychecker

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class CheckResult(val valid: Boolean, val status: String, val models: List<String>, val detail: String)

object ApiChecker {
    private fun get(provider: Provider, endpoint: String, apiKey: String): Pair<Int,String> {
        // The request goes only to the explicitly selected provider over HTTPS.
        // It is a read-only GET to retrieve key metadata or a model catalog; no inference endpoint is called.
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12000
            readTimeout = 12000
            setRequestProperty("Accept", "application/json")
            when (provider.auth) {
                "google" -> setRequestProperty("x-goog-api-key", apiKey)
                "anthropic" -> setRequestProperty("x-api-key", apiKey)
                else -> setRequestProperty("Authorization", "Bearer $apiKey")
            }
            provider.extraHeader?.let { setRequestProperty(it.first, it.second) }
        }
        return try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            code to (stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } finally { connection.disconnect() }
    }

    fun check(provider: Provider, apiKey: String): CheckResult {
        if (!provider.validationSupported || provider.baseUrl.isBlank()) {
            return CheckResult(false, "Not verifiable safely", emptyList(),
                "No verified read-only credential-validation endpoint. No request was sent; key was not transmitted.")
        }
        return try {
            val (code, body) = get(provider, provider.baseUrl, apiKey)
            if (code !in 200..299) {
                return CheckResult(false, if (code == 401 || code == 403) "Invalid or access denied" else "Check failed",
                    emptyList(), "HTTP $code • GET only")
            }
            val root = JSONObject(body)
            // OpenRouter's GET /key is the credential-specific check. Fetch its public model catalog
            // only after that succeeds; this second request still goes to OpenRouter and remains GET-only.
            val catalogBody = if (provider.id == "openrouter") {
                val (catalogCode, catalog) = get(provider, "https://openrouter.ai/api/v1/models", apiKey)
                if (catalogCode in 200..299) catalog else ""
            } else body
            val catalogRoot = if (catalogBody.isNotBlank()) JSONObject(catalogBody) else root
            val array = catalogRoot.optJSONArray("data") ?: catalogRoot.optJSONArray("models")
            val models = (0 until (array?.length() ?: 0)).mapNotNull { i ->
                val item = array?.optJSONObject(i) ?: return@mapNotNull null
                item.optString("id").takeIf { it.isNotBlank() && it != "null" }
                    ?: item.optString("name").takeIf { it.isNotBlank() && it != "null" }
            }
            val status = if (provider.id == "openrouter") {
                val data = root.optJSONObject("data")
                if (data == null) "Response received" else "Key recognized"
            } else "Valid"
            CheckResult(true, status, models, "HTTP $code • GET only")
        } catch (e: Exception) {
            CheckResult(false, "Could not verify", emptyList(), e.javaClass.simpleName)
        }
    }
}
