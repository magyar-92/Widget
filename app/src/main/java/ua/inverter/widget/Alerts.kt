package ua.inverter.widget

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import kotlin.math.roundToInt

/** Сповіщення про низький заряд АКБ. */
object Alerts {
    private const val CHANNEL = "battery_low"
    private const val NOTIFICATION_ID = 30
    private const val BOILER_CHANNEL = "boiler_hot"
    private const val BOILER_NOTIFICATION_ID = 31

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, "Низький заряд АКБ", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Сповіщення, коли заряд акумулятора падає нижче порогу"
            nm.createNotificationChannel(ch)
        }
        if (nm.getNotificationChannel(BOILER_CHANNEL) == null) {
            val ch = NotificationChannel(BOILER_CHANNEL, "Перегрів котла", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Сповіщення, коли температура котла досягає порогу перегріву"
            nm.createNotificationChannel(ch)
        }
    }

    fun canNotify(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /**
     * Викликається після кожного оновлення з фонового потоку.
     * Одне сповіщення (і одна голосова фраза) на кожне падіння нижче порогу.
     */
    fun check(ctx: Context, r: Reading) {
        val soc = r.soc ?: return
        val prefs = Prefs(ctx)
        val threshold = prefs.alertThreshold
        if (soc < threshold && !prefs.lowAlerted) {
            prefs.lowAlerted = true
            show(ctx, "🔋 Заряд АКБ ${soc.roundToInt()}%", "Нижче $threshold %. Варто зменшити навантаження.")
            if (prefs.voiceAlerts) {
                // чекаємо кінця фрази, щоб Android не зупинив фонову задачу посеред мовлення
                Speaker.speak(ctx, Speaker.lowBatteryText(soc.roundToInt(), r.loadW?.roundToInt()), wait = true)
            }
        } else if (soc >= threshold + 5 && prefs.lowAlerted) {
            prefs.lowAlerted = false // заряд відновився — наступне падіння знову сповістить
        }
    }

    /**
     * Перегрів котла: одне сповіщення (і одна голосова фраза) на кожен перегрів.
     * Скидається, коли сервер знову повідомляє статус «ok».
     */
    fun checkBoiler(ctx: Context, b: BoilerReading) {
        val prefs = Prefs(ctx)
        when (b.status) {
            "hot" -> if (!prefs.boilerHotAlerted) {
                prefs.boilerHotAlerted = true
                val t = b.temp?.roundToInt()
                show(
                    ctx, "🔥 Котел ${t ?: "--"}°C", "Температура котла досягла порогу перегріву. Перевірте котел.",
                    BOILER_CHANNEL, BOILER_NOTIFICATION_ID, R.drawable.ic_stat_boiler,
                )
                if (prefs.voiceAlerts && t != null) Speaker.speak(ctx, Speaker.boilerHotText(t), wait = true)
            }
            "ok" -> prefs.boilerHotAlerted = false
        }
    }

    fun show(
        ctx: Context,
        title: String,
        text: String,
        channel: String = CHANNEL,
        id: Int = NOTIFICATION_ID,
        icon: Int = R.drawable.ic_stat_battery,
    ) {
        if (!canNotify(ctx)) return
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = android.app.Notification.Builder(ctx, channel)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(id, n)
    }
}
