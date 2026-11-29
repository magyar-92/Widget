package ua.inverter.widget

import android.content.Context

/** Налаштування та останні показники (SharedPreferences). Пароль зберігається лише як SHA-1. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("inverter", Context.MODE_PRIVATE)

    private fun str(k: String): String? = sp.getString(k, null)
    private fun put(k: String, v: String?) = sp.edit().putString(k, v).apply()
    private fun dbl(k: String): Double? = str(k)?.toDoubleOrNull()
    private fun putDbl(k: String, v: Double?) = put(k, v?.toString())

    var user: String?
        get() = str("user")
        set(v) = put("user", v)
    var pwdSha1: String?
        get() = str("pwdSha1")
        set(v) = put("pwdSha1", v)
    var companyKey: String
        get() = str("companyKey") ?: InverterApi.DEFAULT_COMPANY_KEY
        set(v) = put("companyKey", v)
    /** SN інвертора або логера, якщо в акаунті кілька пристроїв (необов'язково). */
    var wantedSn: String?
        get() = str("wantedSn")
        set(v) = put("wantedSn", v)

    // Знайдений пристрій
    var pn: String?
        get() = str("pn")
        set(v) = put("pn", v)
    var sn: String?
        get() = str("sn")
        set(v) = put("sn", v)
    var devcode: String?
        get() = str("devcode")
        set(v) = put("devcode", v)
    var devaddr: String?
        get() = str("devaddr")
        set(v) = put("devaddr", v)

    // Токен API
    var token: String?
        get() = str("token")
        set(v) = put("token", v)
    var secret: String?
        get() = str("secret")
        set(v) = put("secret", v)
    var tokenExp: Long
        get() = sp.getLong("tokenExp", 0L)
        set(v) = sp.edit().putLong("tokenExp", v).apply()

    // Останні показники
    var soc: Double?
        get() = dbl("soc")
        set(v) = putDbl("soc", v)
    var loadW: Double?
        get() = dbl("loadW")
        set(v) = putDbl("loadW", v)
    var loadPct: Double?
        get() = dbl("loadPct")
        set(v) = putDbl("loadPct", v)
    var batteryV: Double?
        get() = dbl("batteryV")
        set(v) = putDbl("batteryV", v)
    var pvW: Double?
        get() = dbl("pvW")
        set(v) = putDbl("pvW", v)
    /** Поріг сповіщення про низький заряд, %. */
    var alertThreshold: Int
        get() = sp.getInt("alertThreshold", 30)
        set(v) = sp.edit().putInt("alertThreshold", v).apply()
    /** Озвучувати попередження про низький заряд голосом. */
    var voiceAlerts: Boolean
        get() = sp.getBoolean("voiceAlerts", true)
        set(v) = sp.edit().putBoolean("voiceAlerts", v).apply()
    /** Чи вже надіслано сповіщення (скидається, коли заряд піднявся на 5 % вище порогу). */
    var lowAlerted: Boolean
        get() = sp.getBoolean("lowAlerted", false)
        set(v) = sp.edit().putBoolean("lowAlerted", v).apply()
    var lastSuccess: Long
        get() = sp.getLong("lastSuccess", 0L)
        set(v) = sp.edit().putLong("lastSuccess", v).apply()
    var lastAttempt: Long
        get() = sp.getLong("lastAttempt", 0L)
        set(v) = sp.edit().putLong("lastAttempt", v).apply()
    var lastError: String?
        get() = str("lastError")
        set(v) = put("lastError", v)
    /** Тимчасовий напис замість часу оновлення ("оновлюю…"). */
    var status: String?
        get() = str("status")?.takeIf { System.currentTimeMillis() - sp.getLong("statusAt", 0L) < 90_000 }
        set(v) = sp.edit().putString("status", v).putLong("statusAt", System.currentTimeMillis()).apply()

    // Котел (сервер boiler_server.py)
    var boilerUrl: String
        get() = str("boilerUrl") ?: BoilerApi.DEFAULT_URL
        set(v) = put("boilerUrl", v)
    /** Ключ доступу до сервера котла (api_key з config.json). Порожній — котел не показується. */
    var boilerKey: String?
        get() = str("boilerKey")
        set(v) = put("boilerKey", v)
    val boilerEnabled: Boolean
        get() = !boilerKey.isNullOrBlank()
    var boilerTemp: Double?
        get() = dbl("boilerTemp")
        set(v) = putDbl("boilerTemp", v)
    var boilerStatus: String?
        get() = str("boilerStatus")
        set(v) = put("boilerStatus", v)
    var boilerLastSuccess: Long
        get() = sp.getLong("boilerLastSuccess", 0L)
        set(v) = sp.edit().putLong("boilerLastSuccess", v).apply()
    var boilerError: String?
        get() = str("boilerError")
        set(v) = put("boilerError", v)
    /** Чи вже надіслано сповіщення про перегрів (скидається, коли котел охолов до «ok»). */
    var boilerHotAlerted: Boolean
        get() = sp.getBoolean("boilerHotAlerted", false)
        set(v) = sp.edit().putBoolean("boilerHotAlerted", v).apply()

    fun saveBoiler(b: BoilerReading) {
        boilerTemp = b.temp
        boilerStatus = b.status
        boilerLastSuccess = System.currentTimeMillis()
        boilerError = b.error
    }

    fun saveReading(r: Reading) {
        soc = r.soc
        loadW = r.loadW
        loadPct = r.loadPct
        batteryV = r.batteryV
        pvW = r.pvW
        lastSuccess = System.currentTimeMillis()
        lastError = null
    }

    fun forgetDevice() {
        pn = null; sn = null; devcode = null; devaddr = null
        token = null; secret = null; tokenExp = 0L
    }
}
