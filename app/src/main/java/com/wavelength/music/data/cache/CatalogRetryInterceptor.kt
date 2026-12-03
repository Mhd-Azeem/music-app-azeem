package com.wavelength.music.data.cache

import java.io.IOException
import java.net.ProtocolException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLException
import kotlin.random.Random
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/** Retries transient catalog reads only. Server cooldowns apply per host. */
internal class CatalogRetryInterceptor : Interceptor {
    private val cooldowns = ConcurrentHashMap<String, Long>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.method != "GET") return chain.proceed(request)
        val host = request.url.host
        repeat(3) { attempt ->
            if (chain.call().isCanceled()) throw IOException("Request cancelled")
            val remaining = (cooldowns[host] ?: 0L) - System.currentTimeMillis()
            if (remaining > 0) {
                return Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(429).message("Provider cooldown")
                    .header("Retry-After", ((remaining + 999) / 1000).toString())
                    .body("".toResponseBody()).build()
            }
            val response = try {
                chain.proceed(request)
            } catch (error: IOException) {
                if (attempt == 2 || error is SSLException || error is ProtocolException || chain.call().isCanceled()) {
                    throw error
                }
                pause(chain, attempt)
                return@repeat
            }
            val retryAfter = response.header("Retry-After")
            if (response.code == 429 || (response.code == 503 && retryAfter != null)) {
                val now = System.currentTimeMillis()
                val until = retryAfter?.toLongOrNull()?.let { seconds ->
                    now + seconds.coerceIn(0L, (Long.MAX_VALUE - now) / 1000) * 1000
                } ?: retryAfter?.let {
                    runCatching { SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US).parse(it)?.time }
                        .getOrNull()
                } ?: (now + 30_000)
                cooldowns.merge(host, until, ::maxOf)
                return response
            }
            if (attempt == 2 || response.code !in setOf(502, 503, 504)) return response
            response.close()
            pause(chain, attempt)
        }
        error("Retry loop exhausted")
    }

    private fun pause(chain: Interceptor.Chain, attempt: Int) {
        val delayMs = (200L shl attempt) + Random.nextLong(150)
        try {
            Thread.sleep(delayMs)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IOException("Request interrupted", error)
        }
        if (chain.call().isCanceled()) throw IOException("Request cancelled")
    }
}
