package com.zann.engine.net

import com.zann.engine.json.at
import com.zann.engine.json.str
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Language and country that YouTube should answer in. */
data class YtLocale(val hl: String = "id", val gl: String = "ID")

/** A failed call: [status] is the HTTP status (0 when the network failed). */
class YtException(val status: Int, message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Talks to YouTube's InnerTube API (`/youtubei/v1/...`). This is the iPhone version of the Android engine's class of the same name:
 * the same request shape, on Ktor instead of OkHttp, and without the account login, upload and proxy parts (not in tahap 3).
 */
class InnerTube(
    val http: HttpClient,
    var locale: YtLocale = YtLocale(),
) {
    private val visitorLock = Mutex()
    private var visitor: String? = null

    internal val json = Json { ignoreUnknownKeys = true }

    /** POSTs [endpoint] with the client context plus [body]; [query] adds URL parameters (continuations). */
    @Suppress("UNUSED_PARAMETER")
    suspend fun call(
        profile: ClientProfile,
        endpoint: String,
        query: Map<String, String> = emptyMap(),
        withLogin: Boolean = true,
        language: YtLocale? = null,
        body: JsonObjectBuilder.() -> Unit = {},
    ): JsonObject {
        val visitorId = visitorData()
        val loc = language ?: locale
        val payload =
            buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", profile.clientName)
                        put("clientVersion", profile.clientVersion)
                        put("hl", loc.hl)
                        put("gl", loc.gl)
                        if (visitorId != null) put("visitorData", visitorId)
                        for ((k, v) in profile.fields) {
                            when (v) {
                                is Number -> put(k, v)
                                is Boolean -> put(k, v)
                                else -> put(k, v.toString())
                            }
                        }
                    }
                    putJsonObject("user") { put("lockedSafetyMode", false) }
                }
                body()
            }
        val address = "https://${profile.host}/youtubei/v1/$endpoint"
        val text =
            try {
                val resp =
                    http.post(address) {
                        url {
                            parameters.append("prettyPrint", "false")
                            for ((k, v) in query) parameters.append(k, v)
                        }
                        contentType(ContentType.Application.Json)
                        setBody(payload.toString())
                        header("User-Agent", profile.userAgent)
                        header("X-YouTube-Client-Name", profile.clientId.toString())
                        header("X-YouTube-Client-Version", profile.clientVersion)
                        header("Origin", profile.origin)
                        header("Referer", profile.origin + "/")
                        if (visitorId != null) header("X-Goog-Visitor-Id", visitorId)
                    }
                val answer = resp.bodyAsText()
                if (!resp.status.isSuccess()) throw YtException(resp.status.value, "$endpoint answered HTTP ${resp.status.value}: ${answer.take(300)}")
                answer
            } catch (e: YtException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw YtException(0, "$endpoint failed: ${e.message}", e)
            }
        val root = json.parseToJsonElement(text) as? JsonObject ?: throw YtException(200, "$endpoint answered no object")
        if (visitorId == null) root.at("responseContext", "visitorData").str()?.let { visitor = it }
        return root
    }

    /** The stored visitor id; asks YouTube for one the first time. */
    suspend fun visitorData(): String? {
        visitor?.let { return it }
        return visitorLock.withLock {
            visitor?.let { return@withLock it }
            val fresh =
                try {
                    val p = Clients.WEB_MUSIC
                    val payload =
                        buildJsonObject {
                            putJsonObject("context") {
                                putJsonObject("client") {
                                    put("clientName", p.clientName)
                                    put("clientVersion", p.clientVersion)
                                    put("hl", locale.hl)
                                    put("gl", locale.gl)
                                }
                            }
                        }
                    val resp =
                        http.post("https://${p.host}/youtubei/v1/visitor_id?prettyPrint=false") {
                            contentType(ContentType.Application.Json)
                            setBody(payload.toString())
                            header("User-Agent", p.userAgent)
                            header("X-YouTube-Client-Name", p.clientId.toString())
                            header("X-YouTube-Client-Version", p.clientVersion)
                            header("Origin", p.origin)
                        }
                    if (resp.status.isSuccess()) json.parseToJsonElement(resp.bodyAsText()).at("responseContext", "visitorData").str() else null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            if (fresh != null) visitor = fresh
            fresh
        }
    }
}
