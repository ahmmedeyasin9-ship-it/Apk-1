package com.archer.ai

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class Msg(val role: String, val text: String)

class BrainResult(val reply: String, val actions: List<JSONObject>)

object Brain {
    private fun system(store: Store): String {
        val mem = store.list("memory").joinToString("\n") { "- $it" }.ifEmpty { "(kichu nai)" }
        val tasks = store.list("tasks").joinToString("\n") { "- $it" }.ifEmpty { "(kichu nai)" }
        val lang = if (store.lang == "bn") "Bangla (user jodi English-e bole, English-e uttor dao)" else "English"
        return """
${store.soul}
User-er naam: ${store.userName.ifEmpty { "jani na" }}.
Default bhasha: $lang. Uttor chhoto rakho, mukhe bolar moto; markdown/emoji dio na.

Tumi Android phone-e chalo. Tumi nicher action gulo chalate paro. SHUDHU ekta JSON object dao, onno kichu na:
{"reply":"<ja bolbe>","actions":[ ... ]}
Action type gulo:
{"type":"open_app","name":"whatsapp"}
{"type":"call","name":"contact naam" ba "number":"01xxxxxxxxx"}  (shorashori call kore dey)
{"type":"whatsapp","to":"naam ba number","text":"message"}  (WhatsApp-e message nije theke pathiye dey)
{"type":"sms","to":"naam ba number","text":"message"}  (SMS pathiye dey)
Call/message-er age reply-te boliye dao kake ki pathacho.
{"type":"search","query":"..."}
{"type":"open_url","url":"https://..."}
{"type":"camera"}
{"type":"news"}   (AI news panel dekhao)
{"type":"add_task","text":"..."}
{"type":"remember","text":"user-er somporke dorkari tothyo"}
{"type":"scroll","dir":"down"|"up"}   (Accessibility lagbe)
{"type":"back"}  {"type":"home"}
{"type":"click","text":"screen-e thaka button/text"}  (Accessibility lagbe)
Action lagle na hole "actions":[] dao. Kono kichu guess kore pathiyo na; na bujhle jiggesh koro.

Tomar memory:
$mem

User-er aajker task:
$tasks
""".trimIndent()
    }

    /** Key lagbe na emon chhoto command. */
    fun offline(t: String): BrainResult? {
        val x = t.trim()
        val bn = "০১২৩৪৫৬৭৮৯"
        val d = x.map { c -> if (c in bn) ('0' + bn.indexOf(c)) else c }.joinToString("")
        fun act(vararg kv: Pair<String, String>) = JSONObject().apply { kv.forEach { put(it.first, it.second) } }
        Regex("^(?:open|ওপেন|খোলো|খোল)\\s+(.+)", RegexOption.IGNORE_CASE).find(x)?.let {
            return BrainResult("Khulchhi.", listOf(act("type" to "open_app", "name" to it.groupValues[1])))
        }
        Regex("^(.+?)\\s+(?:খোলো|খোল|khol|kholo|open)$", RegexOption.IGNORE_CASE).find(x)?.let {
            return BrainResult("Khulchhi.", listOf(act("type" to "open_app", "name" to it.groupValues[1])))
        }
        Regex("^(?:call|কল)\\s*(?:dao|দাও)?\\s*([+\\d][\\d\\s-]{6,})", RegexOption.IGNORE_CASE).find(d)?.let {
            return BrainResult("Call korchhi.", listOf(act("type" to "call", "number" to it.groupValues[1])))
        }
        Regex("^(?:task|টাস্ক|কাজ)\\s+(.+)", RegexOption.IGNORE_CASE).find(x)?.let {
            return BrainResult("Task-e rakhlam.", listOf(act("type" to "add_task", "text" to it.groupValues[1])))
        }
        Regex("^(?:search|সার্চ|খুঁজো|খোঁজো)\\s+(.+)", RegexOption.IGNORE_CASE).find(x)?.let {
            return BrainResult("Search korchhi.", listOf(act("type" to "search", "query" to it.groupValues[1])))
        }
        Regex("^(?:remember|মনে রাখো|mone rakho)\\s+(.+)", RegexOption.IGNORE_CASE).find(x)?.let {
            return BrainResult("Mone rakhlam.", listOf(act("type" to "remember", "text" to it.groupValues[1])))
        }
        if (x.length < 30 && Regex("news|নিউজ|খবর", RegexOption.IGNORE_CASE).containsMatchIn(x))
            return BrainResult("Nao, news dekhachhi.", listOf(act("type" to "news")))
        return null
    }

    private fun askGemini(store: Store, h: List<Msg>): BrainResult {
        val model = store.model.let { if (it.isBlank() || it.startsWith("claude")) "gemini-2.5-flash" else it }
        val contents = JSONArray()
        for (m in h) contents.put(JSONObject()
            .put("role", if (m.role == "assistant") "model" else "user")
            .put("parts", JSONArray().put(JSONObject().put("text", m.text))))
        val body = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system(store)))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
        val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000; c.readTimeout = 60000
        c.doOutput = true
        c.setRequestProperty("content-type", "application/json")
        c.setRequestProperty("x-goog-api-key", store.apiKey)
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)
            ?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) {
            val msg = try { JSONObject(text).getJSONObject("error").getString("message") } catch (_: Exception) { "HTTP $code" }
            return BrainResult("Error: $msg", emptyList())
        }
        val parts = JSONObject(text).getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
        return parse(sb.toString())
    }

    fun ask(store: Store, history: List<Msg>): BrainResult {
        offline(history.lastOrNull()?.text ?: "")?.let { return it }
        if (store.apiKey.isBlank()) return BrainResult("Age Settings-e API key dao. Key chhara shudhu chhoto command cholbe.", emptyList())
        val msgs = JSONArray()
        var h = history.takeLast(14)
        while (h.isNotEmpty() && h.first().role != "user") h = h.drop(1)
        if (!store.apiKey.startsWith("sk-ant")) return askGemini(store, h)
        for (m in h) msgs.put(JSONObject().put("role", m.role).put("content", m.text))
        val body = JSONObject()
            .put("model", store.model.ifBlank { "claude-sonnet-5-5" })
            .put("max_tokens", 700)
            .put("system", system(store))
            .put("messages", msgs)

        val c = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000; c.readTimeout = 60000
        c.doOutput = true
        c.setRequestProperty("content-type", "application/json")
        c.setRequestProperty("x-api-key", store.apiKey)
        c.setRequestProperty("anthropic-version", "2023-06-01")
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)
            ?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) {
            val msg = try { JSONObject(text).getJSONObject("error").getString("message") } catch (_: Exception) { "HTTP $code" }
            return BrainResult("Error: $msg", emptyList())
        }
        val raw = JSONObject(text).getJSONArray("content").getJSONObject(0).getString("text")
        return parse(raw)
    }

    private fun parse(raw: String): BrainResult {
        val s = raw.indexOf('{'); val e = raw.lastIndexOf('}')
        if (s < 0 || e <= s) return BrainResult(raw.trim(), emptyList())
        return try {
            val o = JSONObject(raw.substring(s, e + 1))
            val acts = mutableListOf<JSONObject>()
            val a = o.optJSONArray("actions")
            if (a != null) for (i in 0 until a.length()) a.optJSONObject(i)?.let { acts.add(it) }
            BrainResult(o.optString("reply", ""), acts)
        } catch (_: Exception) {
            BrainResult(raw.trim(), emptyList())
        }
    }
}
