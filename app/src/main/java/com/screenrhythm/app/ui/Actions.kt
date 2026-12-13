package com.screenrhythm.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.screenrhythm.app.data.DailyReport
import com.screenrhythm.app.util.Fmt

fun openUsageAccess(context: Context) {
    val withPackage = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallback = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(withPackage) }
        .recoverCatching { context.startActivity(fallback) }
}

fun shareReport(context: Context, report: DailyReport) {
    val stats = report.stats
    val text = buildString {
        appendLine("【屏幕节律】${stats.date} 日报 · ${report.score} 分")
        appendLine(report.state.title)
        appendLine(report.summary)
        appendLine()
        appendLine("屏幕时间：${Fmt.hm(stats.totalMinutes)}｜解锁 ${stats.unlocks} 次")
        stats.sleep?.let {
            appendLine("昨夜睡眠：${Fmt.hm(it.durationMinutes)}（${Fmt.clock(it.startMillis)}–${Fmt.clock(it.endMillis)}）")
        }
        appendLine("深夜用机：${stats.nightMinutes} 分钟｜最长连续：${stats.longestSessionMinutes} 分钟")
        if (stats.apps.isNotEmpty()) {
            appendLine(
                "常用应用：" + stats.apps.take(3)
                    .joinToString("、") { "${it.label} ${Fmt.hm(it.minutes)}" }
            )
        }
        appendLine()
        report.advice.forEachIndexed { index, advice ->
            appendLine("${index + 1}. ${advice.title}")
            appendLine(advice.body)
            appendLine()
        }
        appendLine("—— 由「屏幕节律」生成，数据只保存在本机。")
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "屏幕节律 ${stats.date} 日报")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "分享日报")) }
}
