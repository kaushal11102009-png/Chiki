package com.chiki.apikeychecker

data class Provider(val id: String, val label: String, val baseUrl: String, val auth: String, val extraHeader: Pair<String,String>? = null)

object Providers {
    val all = listOf(
        Provider("openai","OpenAI","https://api.openai.com/v1/models","bearer"),
        Provider("gemini","Google Gemini","https://generativelanguage.googleapis.com/v1beta/models","google"),
        Provider("anthropic","Anthropic","https://api.anthropic.com/v1/models","bearer", "anthropic-version" to "2023-06-01"),
        Provider("groq","Groq","https://api.groq.com/openai/v1/models","bearer"),
        Provider("deepseek","DeepSeek","https://api.deepseek.com/models","bearer"),
        Provider("mistral","Mistral","https://api.mistral.ai/v1/models","bearer"),
        Provider("openrouter","OpenRouter","https://openrouter.ai/api/v1/models","bearer")
    )
}
