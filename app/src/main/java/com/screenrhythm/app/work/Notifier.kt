package com.screenrhythm.app.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.screenrhythm.app.MainActivity
import com.screenrhythm.app.R
import com.screenrhythm.app.data.DailyReport
import com.screenrhythm.app.util.Fmt
import java.time.LocalDate

object Notifier {

    private const val CHANNEL_ID = "daily_report"
    private const val NOTIFICATION_ID = 1001

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "每日报告",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "每天凌晨生成前一日报告后提醒一次"
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    fun showDailyReport(context: Context, report: DailyReport) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val date = runCatching { LocalDate.parse(report.stats.date) }.getOrDefault(LocalDate.now())
        val sleepText = report.stats.sleep?.let { "｜睡眠 ${Fmt.hm(it.durationMinutes)}" } ?: ""
        val title = "${Fmt.dateCn(date)}报告已生成 · ${report.score} 分"
        val text = "${report.state.title}｜屏幕 ${Fmt.hm(report.stats.totalMinutes)}$sleepText"

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }
}
