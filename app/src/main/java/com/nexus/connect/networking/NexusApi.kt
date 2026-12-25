package com.nexus.connect.networking

import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Immutable connection endpoint captured by transfers so a reconnect cannot alter a running job. */
data class ApiEndpoint(val host: String, val port: Int, val token: String = "") {
    val baseUrl: String
        get() {
            val h = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
            return "http://$h:$port"
        }
}

data class HttpResult(
    val code: Int,
    val body: String,
    val headers: Headers = Headers.headersOf(),
    val error: String? = null
) {
    val ok: Boolean get() = code in 200..299 && error == null
    fun json(): JSONObject? = try {
        if (body.isBlank()) null else JSONObject(body)
    } catch (_: Exception) {
        null
    }

    fun errorMessage(): String {
        if (error != null) return error
        val obj = json()
        return obj?.optString("error")?.takeIf { it.isNotBlank() }
            ?: "Server returned HTTP $code"
    }
}

/**
 * Tiny OkHttp wrapper for the NEXUS Engine Connect API (protocol v2).
 * All calls are blocking and must run on an IO dispatcher.
 */
class NexusApi {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val octetType = "application/octet-stream".toMediaType()

    fun call(
        endpoint: ApiEndpoint,
        method: String,
        path: String,
        body: okhttp3.RequestBody? = null,
        headers: Map<String, String> = emptyMap(),
        auth: Boolean = true
    ): okhttp3.Call {
        val builder = Request.Builder().url(endpoint.baseUrl + path)
        if (auth && endpoint.token.isNotBlank()) {
            builder.header("Authorization", "Bearer ${endpoint.token}")
        }
        for ((key, value) in headers) builder.header(key, value)
        builder.method(method, body)
        return client.newCall(builder.build())
    }

    fun request(
        endpoint: ApiEndpoint,
        method: String,
        path: String,
        json: JSONObject? = null,
        headers: Map<String, String> = emptyMap(),
        auth: Boolean = true
    ): HttpResult {
        val body = when {
            json != null -> json.toString().toRequestBody(jsonType)
            method in setOf("POST", "PUT", "PATCH") -> ByteArray(0).toRequestBody(octetType)
            else -> null
        }
        return try {
            call(endpoint, method, path, body, headers, auth).execute().use { response ->
                HttpResult(response.code, response.body?.string().orEmpty(), response.headers)
            }
        } catch (e: IOException) {
            HttpResult(0, "", error = e.message ?: "Network error")
        } catch (e: Exception) {
            HttpResult(0, "", error = e.message ?: "Request failed")
        }
    }

    fun get(endpoint: ApiEndpoint, path: String, auth: Boolean = true): HttpResult =
        request(endpoint, "GET", path, auth = auth)

    /** Fetch receiver-hosted art without forwarding its bearer token to another host. */
    fun getImageBytes(endpoint: ApiEndpoint, path: String): ByteArray? {
        val base = endpoint.baseUrl.toHttpUrlOrNull() ?: return null
        val url = base.resolve(path) ?: return null
        if (url.scheme != base.scheme || url.host != base.host || url.port != base.port) return null
        val request = Request.Builder().url(url).apply {
            if (endpoint.token.isNotBlank()) header("Authorization", "Bearer ${endpoint.token}")
        }.get().build()
        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body
                if (!response.isSuccessful || body == null || body.contentLength() > MAX_ARTWORK_BYTES.toLong()) {
                    null
                } else {
                    body.byteStream().use { input ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8 * 1024)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > MAX_ARTWORK_BYTES) return null
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    }
                }
            }
        } catch (_: IOException) {
            null
        }
    }

    fun post(endpoint: ApiEndpoint, path: String, json: JSONObject, auth: Boolean = true): HttpResult =
        request(endpoint, "POST", path, json, auth = auth)

    fun delete(endpoint: ApiEndpoint, path: String, auth: Boolean = true): HttpResult =
        request(endpoint, "DELETE", path, auth = auth)

    /** PUT one upload chunk with Content-Range. Kept as a dedicated method so body bytes are not re-encoded. */
    fun putTransferChunk(endpoint: ApiEndpoint, transferId: String, total: Long, start: Long, bytes: ByteArray): HttpResult {
        val end = start + bytes.size - 1
        return try {
            call(
                endpoint, "PUT", "/api/transfers/$transferId",
                body = bytes.toRequestBody(octetType),
                headers = mapOf("Content-Range" to "bytes $start-$end/$total")
            ).execute().use { response ->
                HttpResult(response.code, response.body?.string().orEmpty(), response.headers)
            }
        } catch (e: IOException) {
            HttpResult(0, "", error = e.message ?: "Network error")
        } catch (e: Exception) {
            HttpResult(0, "", error = e.message ?: "Upload failed")
        }
    }

    private companion object {
        const val MAX_ARTWORK_BYTES = 16 * 1024 * 1024
    }
}
