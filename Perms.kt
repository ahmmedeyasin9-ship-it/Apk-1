package com.archer.ai

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

object Perms {
    val core = listOf(Manifest.permission.RECORD_AUDIO)
    val phone = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS)

    fun granted(ctx: Context, p: String) =
        ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    fun micOk(ctx: Context) = granted(ctx, Manifest.permission.RECORD_AUDIO)
    fun phoneOk(ctx: Context) = phone.all { granted(ctx, it) }
    fun notifOk(ctx: Context) =
        Build.VERSION.SDK_INT < 33 || granted(ctx, Manifest.permission.POST_NOTIFICATIONS)

    fun accessibilityOn(ctx: Context): Boolean {
        val s = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return s.contains(ctx.packageName + "/") && s.contains("ArcherAccessibilityService")
    }

    fun overlayOn(ctx: Context) = Settings.canDrawOverlays(ctx)

    fun batteryOk(ctx: Context): Boolean {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    fun allOk(ctx: Context) = micOk(ctx) && phoneOk(ctx) && notifOk(ctx) &&
        accessibilityOn(ctx) && overlayOn(ctx) && batteryOk(ctx)
}
