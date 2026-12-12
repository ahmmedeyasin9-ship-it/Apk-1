package com.archer.ai

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.net.URLEncoder

object Actions {
    fun run(ctx: Context, store: Store, a: JSONObject, showNews: () -> Unit) {
        try {
            when (a.optString("type")) {
                "open_app" -> openApp(ctx, a.optString("name"))
                "call" -> {
                    val num = a.optString("number").ifBlank { findNumber(ctx, a.optString("name")) ?: "" }
                    if (num.isBlank()) toast(ctx, "Number paini") else {
                        val can = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CALL_PHONE) ==
                            PackageManager.PERMISSION_GRANTED
                        start(ctx, Intent(if (can) Intent.ACTION_CALL else Intent.ACTION_DIAL,
                            Uri.parse("tel:" + Uri.encode(num))))
                    }
                }
                "sms" -> {
                    val to = a.optString("to")
                    val raw = if (to.any { it.isLetter() }) findNumber(ctx, to) else to
                    if (raw.isNullOrBlank()) toast(ctx, "Number paini: $to") else
                        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.SEND_SMS) !=
                            PackageManager.PERMISSION_GRANTED) toast(ctx, "SMS permission dao")
                        else {
                            val sm = if (android.os.Build.VERSION.SDK_INT >= 31)
                                ctx.getSystemService(android.telephony.SmsManager::class.java)
                            else @Suppress("DEPRECATION") android.telephony.SmsManager.getDefault()
                            val text = a.optString("text")
                            sm.sendMultipartTextMessage(raw, null, sm.divideMessage(text), null, null)
                            toast(ctx, "SMS gelo")
                        }
                }
                "whatsapp" -> {
                    val to = a.optString("to")
                    val raw = if (to.any { it.isLetter() }) findNumber(ctx, to) else to
                    val num = normalize(raw ?: "")
                    if (num.isBlank()) toast(ctx, "Number paini: $to") else {
                        val i = Intent(Intent.ACTION_VIEW, Uri.parse(
                            "https://wa.me/$num?text=" + URLEncoder.encode(a.optString("text"), "UTF-8")))
                        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
                            try { ctx.packageManager.getPackageInfo(pkg, 0); i.setPackage(pkg); break }
                            catch (_: Exception) {}
                        }
                        start(ctx, i)
                        val svc = ArcherAccessibilityService.instance
                        if (svc == null) toast(ctx, "Auto-send-er jonno Accessibility on koro")
                        else svc.autoSend()
                    }
                }
                "search" -> start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(
                    "https://www.google.com/search?q=" + URLEncoder.encode(a.optString("query"), "UTF-8"))))
                "open_url" -> start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(a.optString("url"))))
                "camera" -> start(ctx, Intent(MediaStore.ACTION_IMAGE_CAPTURE))
                "news" -> showNews()
                "add_task" -> store.add("tasks", a.optString("text"))
                "remember" -> store.add("memory", a.optString("text"))
                "scroll" -> a11y(ctx) { it.scroll(a.optString("dir") != "up") }
                "back" -> a11y(ctx) { it.global(AccessibilityService.GLOBAL_ACTION_BACK) }
                "home" -> a11y(ctx) { it.global(AccessibilityService.GLOBAL_ACTION_HOME) }
                "click" -> a11y(ctx) { it.clickText(a.optString("text")) }
            }
        } catch (e: Exception) {
            toast(ctx, "Action fail: ${e.message}")
        }
    }

    private fun a11y(ctx: Context, f: (ArcherAccessibilityService) -> Boolean) {
        val s = ArcherAccessibilityService.instance
        if (s == null) toast(ctx, "Settings > Accessibility > ARCHER AI on koro")
        else if (!f(s)) toast(ctx, "Screen-e ota paini")
    }

    private fun toast(ctx: Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()

    private fun start(ctx: Context, i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    private fun openApp(ctx: Context, name: String) {
        val pm = ctx.packageManager
        val q = name.trim().lowercase()
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val hit = pm.queryIntentActivities(main, 0).firstOrNull {
            it.loadLabel(pm).toString().lowercase().contains(q)
        }
        val li = hit?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName) }
        if (li != null) start(ctx, li) else toast(ctx, "App paini: $name")
    }

    private fun normalize(n: String): String {
        var d = n.filter { it.isDigit() }
        if (d.startsWith("01") && d.length == 11) d = "88$d"
        return d
    }

    private fun findNumber(ctx: Context, name: String): String? {
        if (name.isBlank()) return null
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED) return null
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
            arrayOf("%$name%"), null
        )?.use { if (it.moveToFirst()) return it.getString(0) }
        return null
    }
}
