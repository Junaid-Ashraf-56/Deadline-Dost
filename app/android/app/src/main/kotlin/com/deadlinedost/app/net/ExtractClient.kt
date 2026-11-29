package com.deadlinedost.app.net

import com.deadlinedost.app.domain.Extraction
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Client for calling the Lambda extraction endpoint.
 * Handles HTTP status codes per context.md section 7.
 */
class ExtractClient(
    private val apiUrl: String,
    private val accessCode: String
) {
    /**
     * Result of an extraction request.
     */
    sealed class Result {
        data class Success(val extraction: Extraction) : Result()
        data class BadRequest(val message: String) : Result()      // 400 - mark FAILED, continue
        data class Unauthorized(val message: String) : Result()    // 401 - stop, tell user
        data class TempError(val message: String) : Result()       // 502/network - retry
        data class Failed(val message: String) : Result()          // After 5 retries - mark FAILED
    }

    /**
     * Extracts task info from a message.
     * @param text The message text (already filtered by keyword)
     * @param sentAt ISO-8601 timestamp like "2026-11-28T21:00:00+05:00"
     * @return Result indicating success or error type
     */
    fun extract(text: String, sentAt: String): Result {
        return try {
            val url = URL(apiUrl)
            val conn = url.openConnection() as HttpURLConnection
            
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-app-token", accessCode)
            conn.doOutput = true
            conn.connectTimeout = 30000
            conn.readTimeout = 30000
            
            // Sanitize text before sending (section 13)
            val sanitizedText = sanitizeText(text)
            
            // Build request body
            val requestBody = JSONObject().apply {
                put("text", sanitizedText)
                put("sentAt", sentAt)
            }
            
            conn.outputStream.use { os ->
                os.write(requestBody.toString().toByteArray(Charsets.UTF_8))
            }
            
            val responseCode = conn.responseCode
            
            when (responseCode) {
                200 -> {
                    val response = conn.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)
                    val extraction = Extraction.fromJson(response)
                    Result.Success(extraction)
                }
                400 -> {
                    // Bad or too long - mark FAILED, continue
                    val error = conn.errorStream?.use { it.readBytes() }?.toString(Charsets.UTF_8) ?: "Bad request"
                    Result.BadRequest(error)
                }
                401 -> {
                    // Wrong access code - stop, tell user
                    Result.Unauthorized("Invalid access code")
                }
                502 -> {
                    // Temporary - retry
                    Result.TempError("Server error (502)")
                }
                in 500..599 -> {
                    // Other server errors - retry
                    Result.TempError("Server error ($responseCode)")
                }
                else -> {
                    Result.TempError("Unexpected response: $responseCode")
                }
            }
        } catch (e: java.net.SocketTimeoutException) {
            Result.TempError("Connection timeout")
        } catch (e: java.net.UnknownHostException) {
            Result.TempError("No network")
        } catch (e: java.io.IOException) {
            Result.TempError("Network error: ${e.message}")
        } catch (e: Exception) {
            Result.TempError("Error: ${e.message}")
        }
    }

    /**
     * Sanitizes text before sending to server.
     * Replaces phone numbers with [number] per section 13.
     */
    fun sanitizeText(text: String): String {
        var result = text
        
        // Pakistani mobile: +92 followed by 3 and 9 more digits (spaces/dashes allowed)
        val pakistaniMobile = Regex("""\+92[\s-]*3\d{2}[\s-]*\d{7}""")
        result = result.replace(pakistaniMobile, "[number]")
        
        // Pakistani mobile with leading 0: 0 followed by 3 and 9 more digits
        val pakistaniMobileZero = Regex("""0[\s-]*3\d{2}[\s-]*\d{7}""")
        result = result.replace(pakistaniMobileZero, "[number]")
        
        // International: + followed by 10-15 digits
        val international = Regex("""\+\d{10,15}""")
        result = result.replace(international, "[number]")
        
        // Other runs of 10-15 digits
        val otherDigits = Regex("""\d{10,15}""")
        result = result.replace(otherDigits, "[number]")
        
        return result
    }
}
