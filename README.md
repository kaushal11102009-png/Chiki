# Chiki — API Key Checker

Native Android app (Kotlin + Jetpack Compose), minSdk 24.

## Safety design
- The app asks the user to select exactly one provider before a check.
- Checks use HTTPS GET model-list endpoints only. No chat, image, audio, embeddings, POST, or fallback provider probing.
- Keys are encrypted locally with an AES-256-GCM key held by Android Keystore.
- Android backup is disabled. No app-owned server, analytics, or key logging.
- Provider usage, billing, quota, expiry, and plan data are shown as **Not Available** unless a documented read-only endpoint is added and verified. A model-list success does not prove billing balance or remaining quota.

## Currently implemented model-list checks
OpenAI, Google Gemini, Anthropic, Groq, DeepSeek, Mistral, OpenRouter.
xAI and Hugging Face are intentionally not probed until their exact credential-validation endpoint and safe GET semantics are verified.

## Build
Use Android Gradle Plugin 8.7.3, Kotlin 2.0.21, JDK 17. The GitHub Actions workflow requires repository secrets:
- ANDROID_KEYSTORE_BASE64
- ANDROID_KEY_ALIAS
- ANDROID_KEY_PASSWORD
- ANDROID_STORE_PASSWORD

Never commit a keystore or API key. Reuse the same signing keystore for every update.

## Important limitation
Direct client-side API key checking means the selected provider receives the key, as required to validate it. Do not enter production secrets into a device you do not trust.
