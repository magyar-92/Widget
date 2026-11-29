package ua.inverter.widget

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import java.util.concurrent.Executors

/** Екран налаштувань: логін SmartESS, перевірка з'єднання, список усіх полів з хмари. */
class MainActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val prefs = Prefs(this)
        val user = findViewById<EditText>(R.id.user)
        val pwd = findViewById<EditText>(R.id.password)
        val sn = findViewById<EditText>(R.id.sn)
        val threshold = findViewById<EditText>(R.id.threshold)
        val btn = findViewById<Button>(R.id.check)
        val test = findViewById<Button>(R.id.testAlert)
        val voice = findViewById<CheckBox>(R.id.voice)
        val out = findViewById<TextView>(R.id.result)

        val boilerUrl = findViewById<EditText>(R.id.boilerUrl)
        val boilerKey = findViewById<EditText>(R.id.boilerKey)
        val checkBoiler = findViewById<Button>(R.id.checkBoiler)
        boilerUrl.setText(prefs.boilerUrl)
        boilerKey.setText(prefs.boilerKey ?: "")

        checkBoiler.setOnClickListener {
            prefs.boilerUrl = boilerUrl.text.toString().trim().ifEmpty { BoilerApi.DEFAULT_URL }
            prefs.boilerKey = boilerKey.text.toString().trim()
            if (!prefs.boilerEnabled) {
                InverterWidget.render(this)
                out.text = "Ключ порожній — котел у віджеті вимкнено"
                return@setOnClickListener
            }
            checkBoiler.isEnabled = false
            out.text = "Підключаюся до сервера котла…"
            io.execute {
                val b = UpdateWorker.refreshBoiler(this)
                InverterWidget.render(this)
                UpdateWorker.schedule(this)
                val text = if (b == null) {
                    "❌ ${prefs.boilerError ?: "невідома помилка"}"
                } else buildString {
                    append("✅ Котел: ${b.temp?.let { "$it °C" } ?: "немає даних"}\n")
                    append("Статус: ${b.status}")
                    b.error?.let { append("\nПомилка на сервері: $it") }
                    append("\n\nТемпература з'явиться у віджеті «Інвертор» четвертою колонкою.")
                }
                runOnUiThread {
                    out.text = text
                    checkBoiler.isEnabled = true
                }
            }
        }

        user.setText(prefs.user ?: "")
        sn.setText(prefs.wantedSn ?: "")
        threshold.setText(prefs.alertThreshold.toString())
        voice.isChecked = prefs.voiceAlerts
        voice.setOnCheckedChangeListener { _, on -> prefs.voiceAlerts = on }
        askNotificationPermission()

        test.setOnClickListener {
            val lines = mutableListOf<String>()
            if (!Alerts.canNotify(this)) {
                askNotificationPermission()
                lines.add("Дозвольте сповіщення для застосунку «Інвертор» і натисніть ще раз")
            } else {
                Alerts.show(this, "🔋 Тест: заряд АКБ ${prefs.soc?.toInt() ?: "--"}%", "Так виглядатиме сповіщення про низький заряд.")
                lines.add("Тестове сповіщення надіслано")
            }
            if (prefs.voiceAlerts) {
                lines.add("Голос: говорю… (якщо тихо — перевірте гучність сповіщень і беззвучний режим)")
                out.text = lines.joinToString("\n")
                val soc = prefs.soc?.toInt() ?: 25
                Speaker.speak(this, Speaker.lowBatteryText(soc, prefs.loadW?.toInt())) { err ->
                    runOnUiThread {
                        lines[lines.lastIndex] = if (err == null) "Голос: ✅ працює" else "Голос: ❌ $err"
                        out.text = lines.joinToString("\n")
                    }
                }
            } else {
                out.text = lines.joinToString("\n")
            }
        }
        if (prefs.pwdSha1 != null) pwd.hint = getString(R.string.password_saved)
        prefs.lastError?.let { out.text = "Остання помилка: $it" }

        btn.setOnClickListener {
            val u = user.text.toString().trim()
            if (u.isEmpty()) {
                out.text = "Введіть логін SmartESS"
                return@setOnClickListener
            }
            if (u != prefs.user || sn.text.toString().trim() != (prefs.wantedSn ?: "")) prefs.forgetDevice()
            prefs.user = u
            threshold.text.toString().toIntOrNull()?.takeIf { it in 1..99 }?.let {
                if (it != prefs.alertThreshold) prefs.lowAlerted = false
                prefs.alertThreshold = it
            }
            prefs.wantedSn = sn.text.toString().trim()
            val p = pwd.text.toString()
            if (p.isNotEmpty()) {
                prefs.pwdSha1 = InverterApi.sha1(p)
                prefs.forgetDevice()
                pwd.setText("")
                pwd.hint = getString(R.string.password_saved)
            }
            if (prefs.pwdSha1 == null) {
                out.text = "Введіть пароль SmartESS"
                return@setOnClickListener
            }
            btn.isEnabled = false
            out.text = "Підключаюся до хмари…"
            io.execute {
                val started = System.currentTimeMillis()
                val step = { msg: String ->
                    val sec = (System.currentTimeMillis() - started) / 1000
                    runOnUiThread { out.text = "$msg ($sec с)" }
                }
                val text = try {
                    val api = InverterApi(this, step)
                    val dev = if (prefs.sn == null) api.discover() else "Інвертор SN ${prefs.sn}"
                    val r = UpdateWorker.refresh(this, step) ?: throw ApiException(prefs.lastError ?: "невідома помилка")
                    UpdateWorker.schedule(this)
                    buildString {
                        append("✅ $dev\n\n")
                        append("АКБ: ${r.soc?.let { "${it.toInt()}%" } ?: "не знайдено"}\n")
                        append("Навантаження: ${r.loadW?.let { "$it W" } ?: r.loadPct?.let { "$it %" } ?: "не знайдено"}\n")
                        append("Сонце: ${r.pvW?.let { InverterWidget.formatW(it) } ?: "не знайдено"}\n")
                        r.batteryV?.let { append("Напруга АКБ: $it V\n") }
                        append("Сповіщення: нижче ${prefs.alertThreshold}%")
                        append(if (Alerts.canNotify(this@MainActivity)) "\n" else " (сповіщення вимкнені!)\n")
                        append("\nТепер додайте віджет «Інвертор» на головний екран. ")
                        append("Натискання на віджет оновлює дані.\n\n")
                        append("Усі поля з хмари (для діагностики):\n")
                        r.fields.forEach { f -> append("• ${f.label} = ${f.value} ${f.unit}\n") }
                    }
                } catch (e: Exception) {
                    "❌ ${e.message ?: e}"
                }
                runOnUiThread {
                    out.text = text
                    btn.isEnabled = true
                }
            }
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !Alerts.canNotify(this)) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onDestroy() {
        io.shutdown()
        super.onDestroy()
    }
}
