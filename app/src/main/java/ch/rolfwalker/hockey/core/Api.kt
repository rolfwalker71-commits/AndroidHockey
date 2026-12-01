package ch.rolfwalker.hockey.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import ch.rolfwalker.hockey.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

val ApiJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
    isLenient = true
}

sealed class ApiException(message: String) : Exception(message) {
    class Unauthorized : ApiException("Anmeldung erforderlich.")
    class Offline : ApiException("Keine Verbindung.")
    class Http(val code: Int, message: String) : ApiException(message)
    class Decoding(detail: String) : ApiException("Unerwartete Antwort: $detail")
}

/**
 * Talks to the hockeyapp backend. Auth is the `hk_device` cookie: sent from [Prefs.deviceToken] and
 * captured from `Set-Cookie` (login / touch), so app, widgets and workers share one credential.
 */
object Api {
    const val COOKIE = "hk_device"
    val baseUrl: HttpUrl = BuildConfig.API_BASE_URL.toHttpUrl()

    /** Emitted on 401 – the UI logs out. */
    val sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val b = chain.request().newBuilder().header("User-Agent", "androidhockey/${BuildConfig.VERSION_NAME} (Android)")
            if (chain.request().url.host == baseUrl.host) Prefs.deviceToken?.let { b.header("Cookie", "$COOKIE=$it") }
            val resp = chain.proceed(b.build())
            resp.headers("Set-Cookie").firstOrNull { it.startsWith("$COOKIE=") }?.let { c ->
                val v = c.substringAfter("=").substringBefore(";")
                if (v.isNotEmpty()) Prefs.deviceToken = v
            }
            resp
        }
        .build()

    fun url(path: String, query: Map<String, String> = emptyMap()): HttpUrl {
        val b = baseUrl.newBuilder().addPathSegments(path.trimStart('/'))
        query.toSortedMap().forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.build()
    }

    /** Relative logo path ("/api/logos/101152") → absolute URL. */
    fun absolute(pathOrUrl: String?): String? = when {
        pathOrUrl == null -> null
        pathOrUrl.startsWith("http") -> pathOrUrl
        else -> baseUrl.resolve(pathOrUrl)?.toString()
    }

    fun logoUrl(teamId: String) = url("api/logos/$teamId").toString()

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (cont.isActive) cont.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) { cont.resume(response) }
        })
        cont.invokeOnCancellation { runCatching { cancel() } }
    }

    /** Raw request; returns the body text. Throws [ApiException]. */
    suspend fun send(method: String, path: String, query: Map<String, String> = emptyMap(), body: JsonElement? = null): String {
        val rb = body?.let { ApiJson.encodeToString(JsonElement.serializer(), it).toRequestBody("application/json".toMediaType()) }
        val req = Request.Builder().url(url(path, query)).method(method, rb ?: if (method == "GET") null else "".toRequestBody()).build()
        val resp = try { client.newCall(req).await() } catch (e: IOException) { throw ApiException.Offline() }
        resp.use { r ->
            val text = withContext(Dispatchers.IO) { r.body.string() }
            when {
                r.isSuccessful -> return text
                r.code == 401 -> { sessionExpired.tryEmit(Unit); throw ApiException.Unauthorized() }
                else -> {
                    val msg = runCatching { ApiJson.parseToJsonElement(text).jsonObject["error"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                    throw ApiException.Http(r.code, msg ?: "Fehler ${r.code} bei $method /$path")
                }
            }
        }
    }

    suspend fun get(path: String, query: Map<String, String> = emptyMap()) = send("GET", path, query)

    /** `{data: T}` envelope. */
    fun <T> unwrap(text: String, serializer: KSerializer<T>): T = try {
        val obj = ApiJson.parseToJsonElement(text).jsonObject
        ApiJson.decodeFromJsonElement(serializer, obj["data"] ?: JsonObject(emptyMap()))
    } catch (e: Exception) {
        throw ApiException.Decoding(e.message ?: e.toString())
    }

    fun fetchedAt(text: String): String? = runCatching {
        ApiJson.parseToJsonElement(text).jsonObject["meta"]?.jsonObject?.get("fetchedAt")?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    suspend fun <T> fetch(path: String, serializer: KSerializer<T>, query: Map<String, String> = emptyMap()): T = unwrap(get(path, query), serializer)

    suspend fun widget(teamId: String, type: String): WidgetVM = try {
        ApiJson.decodeFromString(WidgetVM.serializer(), get("api/widget/team/$teamId/$type"))
    } catch (e: ApiException) { throw e } catch (e: Exception) { throw ApiException.Decoding(e.message ?: "") }
}

/** Last-known-good responses as offline fallback (like the PWA service worker / iOS DiskCache). */
object DiskCache {
    private lateinit var dir: File

    fun init(context: Context) {
        dir = File(context.cacheDir, "api").apply { mkdirs() }
    }

    private fun file(key: String): File {
        val h = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir, h)
    }

    fun read(key: String): Pair<String, Long>? = runCatching {
        val f = file(key)
        if (f.exists()) f.readText() to f.lastModified() else null
    }.getOrNull()

    fun write(key: String, text: String) { runCatching { file(key).writeText(text) } }

    fun clear() { runCatching { dir.listFiles()?.forEach { it.delete() } } }
}

/** Team logos as bitmaps for notifications and widgets (public endpoint, cached on disk). */
object Logos {
    private lateinit var dir: File

    fun init(context: Context) {
        dir = File(context.filesDir, "logos").apply { mkdirs() }
    }

    fun cached(teamId: String): Bitmap? = File(dir, "$teamId.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    suspend fun get(teamId: String): Bitmap? = cached(teamId) ?: withContext(Dispatchers.IO) {
        runCatching {
            Api.client.newCall(Request.Builder().url(Api.logoUrl(teamId)).build()).execute().use { r ->
                if (!r.isSuccessful) return@runCatching null
                val bytes = r.body.bytes()
                File(dir, "$teamId.png").writeBytes(bytes)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        }.getOrNull()
    }
}
