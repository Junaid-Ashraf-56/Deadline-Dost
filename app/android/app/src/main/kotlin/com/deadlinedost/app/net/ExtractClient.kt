package com.deadlinedost.app.net

import com.deadlinedost.app.domain.Extraction
import org.json.JSONException
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Client for the public Deadline Dost extraction endpoint. */
class ExtractClient(
    private val apiBaseUrl: String
) {
    sealed class Result {
        data class Success(val extraction: Extraction) : Result()
        data class BadRequest(val message: String) : Result()
        data class TempError(val message: String, val diagnostic: String) : Result()
    }

    fun extract(text: String, sentAt: String): Result {
        return try {
            val url = URL("${apiBaseUrl.trimEnd('/')}/extract")
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.setRequestProperty("Content-Type", "application/json")
                connection.doOutput = true
                connection.connectTimeout = 10_000
                connection.readTimeout = 30_000

                val requestBody = JSONObject().apply {
                    put("text", sanitizeText(text))
                    put("sentAt", sentAt)
                }
                connection.outputStream.use { output ->
                    output.write(requestBody.toString().toByteArray(Charsets.UTF_8))
                }

                val responseCode = connection.responseCode
                when (responseCode) {
                    HttpURLConnection.HTTP_OK -> {
                        val response = connection.inputStream.use { it.readBytes() }
                            .toString(Charsets.UTF_8)
                        Result.Success(Extraction.fromJson(response))
                    }
                    HttpURLConnection.HTTP_BAD_REQUEST,
                    HttpURLConnection.HTTP_ENTITY_TOO_LARGE -> Result.BadRequest(
                        "This message could not be processed. Check its content and try again."
                    )
                    else -> temporaryError(connection, responseCode)
                }
            } finally {
                connection.disconnect()
            }
        } catch (_: java.net.SocketTimeoutException) {
            Result.TempError(
                "Couldn't connect right now. Your message is saved and will retry when you're online.",
                "timeout"
            )
        } catch (_: java.net.UnknownHostException) {
            Result.TempError(
                "Couldn't connect right now. Your message is saved and will retry when you're online.",
                "unknown_host"
            )
        } catch (_: java.io.IOException) {
            Result.TempError(
                "Couldn't connect right now. Your message is saved and will retry when you're online.",
                "io_error"
            )
        } catch (_: Exception) {
            Result.TempError(
                "Couldn't process this message right now. It is saved and will retry.",
                "invalid_response"
            )
        }
    }

    private fun temporaryError(
        connection: HttpURLConnection,
        responseCode: Int
    ): Result.TempError {
        val errorCode = connection.errorStream?.use { stream ->
            try {
                JSONObject(stream.readBytes().toString(Charsets.UTF_8)).optString("error")
            } catch (_: JSONException) {
                ""
            }
        }.orEmpty()
        val diagnostic = when {
            responseCode == 429 -> "rate_limited"
            errorCode == "ai_provider_unavailable" -> "ai_provider_unavailable"
            errorCode == "invalid_extraction_response" -> "invalid_extraction_response"
            errorCode == "service_unavailable" -> "backend_unavailable"
            responseCode in 500..599 -> "backend_unavailable"
            else -> "unexpected_http_$responseCode"
        }
        val message = when (diagnostic) {
            "rate_limited" ->
                "The service is busy right now. Your message is saved and will retry."
            "ai_provider_unavailable" ->
                "Message extraction is temporarily unavailable. Your message is saved and will retry."
            "invalid_extraction_response" ->
                "Couldn't process this message right now. It is saved and will retry."
            else ->
                "Couldn't connect right now. Your message is saved and will retry when you're online."
        }
        return Result.TempError(message, diagnostic)
    }

    fun sanitizeText(text: String): String {
        var result = text

        val pakistaniMobile = Regex("""\+92[\s-]*3\d{2}[\s-]*\d{7}""")
        result = result.replace(pakistaniMobile, "[number]")

        val pakistaniMobileZero = Regex("""0[\s-]*3\d{2}[\s-]*\d{7}""")
        result = result.replace(pakistaniMobileZero, "[number]")

        val international = Regex("""\+\d{10,15}""")
        result = result.replace(international, "[number]")

        val otherDigits = Regex("""\d{10,15}""")
        result = result.replace(otherDigits, "[number]")

        return result
    }
}
