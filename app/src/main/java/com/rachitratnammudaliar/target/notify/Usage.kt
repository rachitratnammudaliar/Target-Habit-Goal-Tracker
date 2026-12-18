package com.rachitratnammudaliar.target.notify

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import java.time.LocalDate
import java.time.ZoneId

/**
 * Doomscrolling time, read on the phone with Android's Usage Access. Nothing leaves the device.
 * The person turns Usage Access on for Target in the system settings; until then this returns null.
 */
object Usage {
    val APPS = listOf(
        "com.instagram.android", "com.snapchat.android", "com.facebook.katana", "com.pinterest",
        "com.tinder", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
    )

    @Suppress("DEPRECATION")
    fun allowed(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }

    /** Minutes in Instagram, Snapchat, Facebook, Pinterest, Tinder and TikTok since midnight, or null without permission. */
    fun minutesToday(context: Context): Int? {
        if (!allowed(context)) return null
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val stats = manager.queryAndAggregateUsageStats(start, System.currentTimeMillis())
        val ms = APPS.sumOf { stats[it]?.totalTimeInForeground ?: 0L }
        return (ms / 60000L).toInt()
    }

    /** Foreground time since midnight (millis) for the apps whose package matches [keep], or null without permission. */
    fun foregroundToday(context: Context, keep: (String) -> Boolean): Map<String, Long>? {
        if (!allowed(context)) return null
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return runCatching {
            manager.queryAndAggregateUsageStats(start, System.currentTimeMillis())
                .filterKeys(keep).mapValues { it.value.totalTimeInForeground }
        }.getOrNull()
    }

    fun settingsIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
