package com.deadlinedost.app

import com.deadlinedost.app.net.ExtractClient
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtractClientTest {

    @Test
    fun `sanitizeText replaces phone numbers`() {
        val input = "Call +92-300-1234567 or 03001234567; other 123456789012"
        val result = ExtractClient("http://test").sanitizeText(input)
        assertEquals("Call [number] or [number]; other [number]", result)
    }

    @Test
    fun `successful response parses multiple tasks and posts extract path`() {
        val body = """{
            "action":"CREATE","type":"QUIZ","title":"Database quiz",
            "dueDate":"2026-11-29","dueTime":null,"needsConfirmation":false,"reasons":[],
            "tasks":[
                {"action":"CREATE","type":"QUIZ","title":"Database quiz","dueDate":"2026-11-29","dueTime":null,"needsConfirmation":false,"reasons":[]},
                {"action":"CREATE","type":"ASSIGNMENT","title":"Networks assignment","dueDate":"2026-12-04","dueTime":null,"needsConfirmation":false,"reasons":[]}
            ]
        }"""
        val (requestLine, result) = request(body, 200)

        assertEquals("POST /extract HTTP/1.1", requestLine)
        assertTrue(result is ExtractClient.Result.Success)
        assertEquals(2, (result as ExtractClient.Result.Success).extraction.tasks.size)
    }

    @Test
    fun `provider outage maps to a safe retryable result`() {
        val (_, result) = request(
            """{"error":"ai_provider_unavailable","message":"private provider diagnostic"}""",
            503,
        )

        assertTrue(result is ExtractClient.Result.TempError)
        val temporary = result as ExtractClient.Result.TempError
        assertEquals("ai_provider_unavailable", temporary.diagnostic)
        assertTrue(temporary.message.contains("saved and will retry"))
        assertTrue(!temporary.message.contains("private provider diagnostic"))
    }

    @Test
    fun `rate limit maps to retryable result`() {
        val (_, result) = request("""{"message":"limit"}""", 429)

        assertTrue(result is ExtractClient.Result.TempError)
        assertEquals("rate_limited", (result as ExtractClient.Result.TempError).diagnostic)
    }

    @Test
    fun `backend outage maps to retryable result`() {
        val (_, result) = request(
            """{"error":"extraction_unavailable","message":"private backend diagnostic"}""",
            502,
        )

        assertTrue(result is ExtractClient.Result.TempError)
        val temporary = result as ExtractClient.Result.TempError
        assertEquals("backend_unavailable", temporary.diagnostic)
        assertTrue(!temporary.message.contains("private backend diagnostic"))
    }

    private fun request(body: String, status: Int): Pair<String, ExtractClient.Result> {
        val server = ServerSocket(0)
        val requestLine = AtomicReference("")
        val serverThread = Thread {
            server.accept().use { socket ->
                socket.soTimeout = 5_000
                requestLine.set(socket.getInputStream().bufferedReader().readLine() ?: "")
                val response = body.toByteArray(Charsets.UTF_8)
                socket.getOutputStream().write(
                    (
                        "HTTP/1.1 $status Test\r\n" +
                            "Content-Type: application/json\r\n" +
                            "Content-Length: ${response.size}\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(Charsets.UTF_8) + response
                )
                socket.getOutputStream().flush()
            }
        }
        serverThread.start()
        val result = ExtractClient("http://127.0.0.1:${server.localPort}").extract(
            "Database quiz tomorrow",
            "2026-11-28T21:00:00+05:00",
        )
        serverThread.join(5_000)
        server.close()
        return requestLine.get() to result
    }
}
