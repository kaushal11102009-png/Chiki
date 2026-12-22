package com.chiki.apikeychecker

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class CheckResult(
    val valid: Boolean,
    val status: String,
    val models: List<String>,
    val detail: String,
    val metadata: Map<String, String> = emptyMap()
)

object ApiChecker {
    private fun get(provider: Provider, endpoint: String, apiKey: String): Pair<Int,String> {
        // The request goes only to the explicitly selected provider over HTTPS.
        // It is a read-only GET to retrieve key metadata or a model catalog; no inference endpoint is called.
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false // key kisi doosre address par na jaaye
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
            val disabled: Boolean = provider.id == "openrouter" && (root.optJSONObject("data")?.optBoolean("disabled", false) ?: false)
            val status = if (provider.id == "openrouter") {
                val data = root.optJSONObject("data")
                if (data == null) "Response received" else if (data.optBoolean("disabled", false)) "Key disabled" else "Key recognized"
            } else "Valid"
            val metadata = linkedMapOf<String, String>()
            if (provider.id == "openrouter") {
                val data = root.optJSONObject("data")
                if (data != null) {
                    val fields = listOf(
                        "label" to "Key label", "name" to "Key name",
                        "limit" to "Total limit", "usage" to "Used",
                        "limit_remaining" to "Remaining",
                        "usage_daily" to "Daily usage", "usage_weekly" to "Weekly usage",
                        "usage_monthly" to "Monthly usage", "limit_reset" to "Limit reset",
                        "created_at" to "Created date", "expires_at" to "Expiry date",
                        "disabled" to "Disabled", "include_byok_in_limit" to "BYOK included"
                    )
                    fields.forEach { (field, label) ->
                        if (!data.isNull(field)) metadata[label] = data.opt(field).toString()
                    }
                }
            }
            CheckResult(!disabled, status, models, "HTTP $code • GET only", metadata)
        } catch (e: Exception) {
            CheckResult(false, "Could not verify", emptyList(), e.javaClass.simpleName)
        }
    }
}
