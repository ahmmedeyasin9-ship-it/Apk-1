package com.archer.ai

import android.text.Html
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class NewsItem(val title: String, val desc: String, val link: String)

object News {
    fun fetch(query: String = "artificial intelligence"): List<NewsItem> {
        val u = "https://news.google.com/rss/search?q=" +
            URLEncoder.encode(query, "UTF-8") + "&hl=en-US&gl=US&ceid=US:en"
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 15000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        val items = mutableListOf<NewsItem>()
        c.inputStream.use { s ->
            val p = Xml.newPullParser()
            p.setInput(s, null)
            var inItem = false
            var tag = ""
            var t = ""; var d = ""; var l = ""
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> {
                        tag = p.name
                        if (tag == "item") { inItem = true; t = ""; d = ""; l = "" }
                    }
                    XmlPullParser.TEXT -> if (inItem) when (tag) {
                        "title" -> t += p.text
                        "description" -> d += p.text
                        "link" -> l += p.text
                    }
                    XmlPullParser.END_TAG -> {
                        if (p.name == "item") {
                            inItem = false
                            val clean = Html.fromHtml(d, Html.FROM_HTML_MODE_LEGACY).toString().trim()
                            items.add(NewsItem(t.trim(), clean, l.trim()))
                        }
                        tag = ""
                    }
                }
                ev = p.next()
            }
        }
        return items.take(12)
    }
}
