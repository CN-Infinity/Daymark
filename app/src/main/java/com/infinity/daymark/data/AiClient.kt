package com.infinity.daymark.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * AI 摘要的网络层。只做一件事：把提示词发出去，把文本回复拿回来。
 *
 * 支持两种协议：
 * - OpenAI 兼容（DeepSeek / OpenAI / 大多数国内厂商的兼容端点）
 * - Anthropic（Claude）
 */
object AiClient {

    suspend fun complete(settings: AiSettings, prompt: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (settings.provider.protocol) {
                    AiProtocol.OpenAi -> openAiCompatible(settings, prompt)
                    AiProtocol.Anthropic -> anthropic(settings, prompt)
                }
            }
        }

    private fun openAiCompatible(settings: AiSettings, prompt: String): String {
        val body = JSONObject().apply {
            put("model", settings.effectiveModel)
            put(
                "messages",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                    }
                )
            )
            put("temperature", 0.7)
            put("max_tokens", 1200)
        }
        val conn = open("${settings.effectiveBaseUrl}/chat/completions")
        conn.setRequestProperty("Authorization", "Bearer ${settings.apiKey}")
        val text = post(conn, body.toString())
        val obj = JSONObject(text)
        return obj.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.takeIf { it.isNotBlank() }
            ?: throw IOException(extractError(text))
    }

    private fun anthropic(settings: AiSettings, prompt: String): String {
        val body = JSONObject().apply {
            put("model", settings.effectiveModel)
            put("max_tokens", 1200)
            put(
                "messages",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                    }
                )
            )
        }
        val conn = open("${settings.effectiveBaseUrl}/v1/messages")
        conn.setRequestProperty("x-api-key", settings.apiKey)
        conn.setRequestProperty("anthropic-version", "2023-06-01")
        val text = post(conn, body.toString())
        val obj = JSONObject(text)
        val content = obj.optJSONArray("content")
        val sb = StringBuilder()
        if (content != null) {
            for (i in 0 until content.length()) {
                val part = content.optJSONObject(i) ?: continue
                if (part.optString("type") == "text") sb.append(part.optString("text"))
            }
        }
        return sb.toString().takeIf { it.isNotBlank() } ?: throw IOException(extractError(text))
    }

    private fun open(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        return conn
    }

    private fun post(conn: HttpURLConnection, body: String): String {
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw IOException("HTTP $code：${extractError(text)}")
        return text
    }

    private fun extractError(text: String): String = runCatching {
        val obj = JSONObject(text)
        obj.optJSONObject("error")?.optString("message")
            ?: obj.optString("message")
            ?: text.take(200)
    }.getOrDefault(text.take(200))
}
