package ua.inverter.widget

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Останні дані котла з власного сервера (boiler_server.py на VPS). */
data class BoilerReading(
    val temp: Double?,
    /** ok / warm / hot / stale / unknown — рахує сервер за своїми порогами. */
    val status: String,
    val error: String?,
)

/**
 * Клієнт сервера котла: GET {url}?key={ключ} → JSON
 * {"temp": 62.2, "status": "ok", "error": null, ...}
 */
object BoilerApi {
    const val DEFAULT_URL = "http://5.44.252.138:8090/boiler"

    fun read(prefs: Prefs): BoilerReading {
        val base = prefs.boilerUrl.trim()
        val key = prefs.boilerKey?.trim().orEmpty()
        if (base.isEmpty() || key.isEmpty()) throw ApiException("Котел: не вказано адресу або ключ")

        val sep = if (base.contains("?")) "&" else "?"
        val c = URL(base + sep + "key=" + URLEncoder.encode(key, "UTF-8")).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "inverter-widget/1.3")
        try {
            val code = try {
                c.responseCode
            } catch (e: java.net.UnknownHostException) {
                throw ApiException("Котел: немає інтернету")
            } catch (e: java.net.SocketTimeoutException) {
                throw ApiException("Котел: сервер не відповідає (тайм-аут)")
            } catch (e: java.io.IOException) {
                throw ApiException("Котел: помилка з'єднання (${e.message})")
            }
            if (code == 403) throw ApiException("Котел: невірний ключ")
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw ApiException("Котел: HTTP $code")

            val j = JSONObject(body)
            val temp = if (j.isNull("temp")) null else j.optDouble("temp").takeIf { !it.isNaN() }
            val error = if (j.isNull("error")) null else j.optString("error").takeIf { it.isNotBlank() }
            return BoilerReading(temp, j.optString("status", "unknown"), error)
        } finally {
            c.disconnect()
        }
    }
}
