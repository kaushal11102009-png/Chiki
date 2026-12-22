package com.chiki.apikeychecker

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class CheckResult(val valid: Boolean, val status: String, val models: List<String>, val detail: String)

object ApiChecker {
    fun check(provider: Provider, apiKey: String): CheckResult {
        // This request goes only to the user-selected provider's documented model-list endpoint.
        // It is GET-only and does not generate content, consume inference credits, or probe other providers.
        val connection = (URL(provider.baseUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12000
            readTimeout = 12000
            setRequestProperty("Accept", "application/json")
            when (provider.auth) {
                "google" -> setRequestProperty("x-goog-api-key", apiKey)
                else -> setRequestProperty("Authorization", "Bearer $apiKey")
            }
            provider.extraHeader?.let { setRequestProperty(it.first, it.second) }
        }
        return try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code in 200..299) {
                val root = JSONObject(body)
                val arr = root.optJSONArray("data") ?: root.optJSONArray("models")
                val models = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                    val item = arr?.optJSONObject(i) ?: return@mapNotNull null
                    item.optString("id").takeIf { it.isNotBlank() && it != "null" }
                        ?: item.optString("name").takeIf { it.isNotBlank() && it != "null" }
                }
                CheckResult(true, "Valid", models, "HTTP $code • GET only")
            } else {
                CheckResult(false, if (code == 401 || code == 403) "Invalid or access denied" else "Check failed", emptyList(), "HTTP $code")
            }
        } catch (e: Exception) {
            CheckResult(false, "Could not verify", emptyList(), e.javaClass.simpleName)
        } finally { connection.disconnect() }
    }
}
