package com.habitvault.app.data.ai

import com.habitvault.app.domain.ai.AiConfiguration
import com.habitvault.app.domain.ai.AiError
import com.habitvault.app.domain.ai.AiErrorKind
import com.habitvault.app.domain.ai.AiProvider
import com.habitvault.app.domain.ai.AiRequest
import com.habitvault.app.domain.ai.AiResponse
import com.habitvault.app.domain.ai.AiResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * Provider-independent OpenAI-compatible HTTPS client using built-in [HttpURLConnection].
 *
 * Security controls:
 * - Strictly requires `https://` with a valid non-empty host.
 * - Disables automatic redirects so API credentials can never leak to another host.
 * - Never logs API keys, authorization headers, prompts, or responses.
 * - Respects coroutine cancellation and timeouts.
 */
class OpenAiCompatibleCloudProvider : AiProvider {

    override suspend fun complete(
        configuration: AiConfiguration,
        apiKey: String,
        request: AiRequest
    ): AiResult<AiResponse> = withContext(Dispatchers.IO) {
        if (!configuration.enabled) {
            return@withContext AiResult.Failure(AiError(AiErrorKind.DISABLED, "Cloud AI is disabled in Settings."))
        }
        if (apiKey.isBlank() || configuration.modelName.isBlank()) {
            return@withContext AiResult.Failure(AiError(AiErrorKind.NOT_CONFIGURED, "Configure an API key and model name first."))
        }
        val validatedUrl = validateHttpsEndpoint(configuration.endpointUrl)
            ?: return@withContext AiResult.Failure(
                AiError(AiErrorKind.INVALID_ENDPOINT, "Endpoint must be a valid HTTPS URL (no HTTP or embedded credentials).")
            )

        val bodyJson = JSONObject().apply {
            put("model", configuration.modelName.trim())
            put("max_tokens", request.maxTokens.coerceIn(64, 2_000))
            put("temperature", 0.3)
            if (request.expectJson) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", request.systemPrompt))
                    put(JSONObject().put("role", "user").put("content", request.userPrompt))
                }
            )
        }.toString()

        var connection: HttpURLConnection? = null
        try {
            currentCoroutineContext().ensureActive()
            connection = (validatedUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false // Prevent leaking Authorization header to redirect hosts.
                connectTimeout = request.timeoutMillis.coerceIn(5_000, 30_000)
                readTimeout = request.timeoutMillis.coerceIn(5_000, 30_000)
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            }

            connection.outputStream.use { out ->
                out.write(bodyJson.toByteArray(Charsets.UTF_8))
                out.flush()
            }

            currentCoroutineContext().ensureActive()
            val code = connection.responseCode
            when (code) {
                in 200..299 -> {
                    val responseText = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val content = extractChatCompletionContent(responseText)
                        ?: return@withContext AiResult.Failure(
                            AiError(AiErrorKind.MALFORMED_RESPONSE, "Cloud AI returned an unexpected response structure.")
                        )
                    AiResult.Success(
                        AiResponse(
                            rawText = content,
                            modelUsed = configuration.modelName.trim(),
                            providerHost = validatedUrl.host
                        )
                    )
                }
                in 300..399 -> AiResult.Failure(
                    AiError(
                        AiErrorKind.REDIRECT_BLOCKED,
                        "Blocked redirect from ${validatedUrl.host} to protect your API credential. Configure the final HTTPS endpoint directly."
                    )
                )
                401, 403 -> AiResult.Failure(
                    AiError(AiErrorKind.UNAUTHORIZED, "Authentication rejected (HTTP $code). Check your API credential.")
                )
                429 -> AiResult.Failure(
                    AiError(AiErrorKind.RATE_LIMITED, "Rate limit reached (HTTP 429). Please wait and try again.")
                )
                in 500..599 -> AiResult.Failure(
                    AiError(AiErrorKind.SERVER_ERROR, "Cloud AI service returned HTTP $code. Try again later.")
                )
                else -> AiResult.Failure(
                    AiError(AiErrorKind.SERVER_ERROR, "Unexpected HTTP status $code from cloud AI endpoint.")
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SocketTimeoutException) {
            AiResult.Failure(AiError(AiErrorKind.TIMEOUT, "Cloud AI request timed out. Please try again."))
        } catch (_: UnknownHostException) {
            AiResult.Failure(AiError(AiErrorKind.OFFLINE, "No internet connection or unreachable AI host."))
        } catch (_: IOException) {
            AiResult.Failure(AiError(AiErrorKind.OFFLINE, "Network error while contacting cloud AI service."))
        } catch (_: Exception) {
            AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "Unable to process cloud AI response."))
        } finally {
            connection?.disconnect()
        }
    }

    override suspend fun testConnection(
        configuration: AiConfiguration,
        apiKey: String
    ): AiResult<String> {
        val result = complete(
            configuration = configuration,
            apiKey = apiKey,
            request = AiRequest(
                systemPrompt = "Reply with JSON: {\"ok\": true}",
                userPrompt = "Ping",
                expectJson = true,
                maxTokens = 32,
                timeoutMillis = 15_000
            )
        )
        return when (result) {
            is AiResult.Success -> AiResult.Success("Connected to ${result.value.providerHost} (${result.value.modelUsed}).")
            is AiResult.Failure -> result
        }
    }

    companion object {
        fun validateHttpsEndpoint(rawUrl: String): URL? {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return null
            return try {
                val url = URL(trimmed)
                if (!url.protocol.equals("https", ignoreCase = true)) return null
                if (url.host.isNullOrBlank()) return null
                if (url.userInfo != null) return null
                url
            } catch (_: Exception) {
                null
            }
        }

        internal fun extractChatCompletionContent(responseJson: String): String? {
            return try {
                val root = JSONObject(responseJson)
                val choices = root.optJSONArray("choices") ?: return null
                if (choices.length() == 0) return null
                val first = choices.optJSONObject(0) ?: return null
                val message = first.optJSONObject("message") ?: return null
                message.optString("content", "").takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            }
        }
    }
}
