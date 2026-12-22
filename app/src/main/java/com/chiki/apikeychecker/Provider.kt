package com.chiki.apikeychecker

data class Provider(
    val id: String,
    val label: String,
    val baseUrl: String,
    val auth: String,
    val extraHeader: Pair<String,String>? = null,
    val validationSupported: Boolean = true
)

object Providers {
    val all = listOf(
        Provider("openai","OpenAI","https://api.openai.com/v1/models","bearer"),
        Provider("gemini","Google Gemini","https://generativelanguage.googleapis.com/v1beta/models","google"),
        Provider("anthropic","Anthropic","https://api.anthropic.com/v1/models","anthropic", "anthropic-version" to "2023-06-01"),
        Provider("groq","Groq","https://api.groq.com/openai/v1/models","bearer"),
        Provider("deepseek","DeepSeek","https://api.deepseek.com/models","bearer"),
        Provider("mistral","Mistral","https://api.mistral.ai/v1/models","bearer"),
        Provider("openrouter","OpenRouter","https://openrouter.ai/api/v1/key","bearer"),
        Provider("xai","xAI","https://api.x.ai/v1/models","bearer"),
        // Hugging Face's public model catalog is not proof that a supplied token is valid.
        // Keep it visible, but do not send a token to an unverified validation endpoint.
        Provider("huggingface","Hugging Face","", "bearer", validationSupported = false)
    )
}
