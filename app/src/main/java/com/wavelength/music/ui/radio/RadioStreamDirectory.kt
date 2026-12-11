package com.wavelength.music.ui.radio

import android.content.Context
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

internal object RadioStreamDirectory {
    private const val URL = "https://raw.githubusercontent.com/Mhd-Azeem/music-app-azeem/feature/email-activation-access/radio-streams.json"
    private const val MAX_BYTES = 32768L
    private val client = OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS)
        .followSslRedirects(false).build()
    private fun prefs(context: Context) = context.getSharedPreferences("azradiofm", Context.MODE_PRIVATE)

    suspend fun refresh(context: Context, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val prefs = prefs(context)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong("streams_checked", 0L) in 0 until 6 * 3600_000L) return@withContext true
        try {
            client.newCall(Request.Builder().url(URL).build()).execute().use { response ->
                val source = response.body?.source() ?: return@withContext false
                if (!response.isSuccessful || source.request(MAX_BYTES + 1)) return@withContext false
                val json = JSONObject(source.readUtf8())
                prefs.edit().putString("streams_json", json.toString()).putLong("streams_checked", now).apply()
                true
            }
        } catch (_: IOException) {
            false
        } catch (_: org.json.JSONException) {
            false
        }
    }

    fun sources(context: Context, station: Station): List<String> {
        val entry = runCatching {
            JSONObject(prefs(context).getString("streams_json", "{}").orEmpty()).optJSONObject(station.id)
        }.getOrNull()
        fun url(key: String) = entry?.optString(key)?.toHttpUrlOrNull()
            ?.takeIf { it.isHttps && it.username.isEmpty() && it.password.isEmpty() }?.toString()
        val saver = dataSaver(context)
        return listOfNotNull(
            if (saver) url("low") else null,
            url("primary") ?: station.stream,
            url("backup"),
            station.stream
        ).distinct()
    }

    fun dataSaver(context: Context): Boolean = prefs(context).getBoolean("radio_data_saver", false)

    fun setDataSaver(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("radio_data_saver", enabled).apply()
    }
}
