package de.dgstudios.iptvstream.core.browser

/**
 * Seiten-Umgang im TV-/Handy-Browser: Verlauf, Scroll, D-Pad-Erkennung, Themenfarbe, Sprung in die Leiste.
 * Reine Logik, ohne Gerät testbar. Kein fremder Code.
 */
object PageNav {
    const val EDGE_WAIT_MS = 120L

    data class Probe(val scroll: Long, val focus: String, val inInput: Boolean)

    data class Hit(val href: String? = null, val src: String? = null, val text: String? = null) {
        val hasLink get() = !href.isNullOrBlank()
        val hasImage get() = !src.isNullOrBlank()
        val link: String? get() = href?.takeIf { it.isNotBlank() } ?: src?.takeIf { it.isNotBlank() }
    }

    data class Tab(var url: String, var title: String = "", var scrollY: Int = 0)

    class Tabs {
        val items = mutableListOf<Tab>()
        var index = 0
            private set
        val current: Tab? get() = items.getOrNull(index)
        val size get() = items.size

        fun open(url: String, title: String = "", fromCurrent: Boolean = true): Tab {
            current?.let { if (fromCurrent && it.url.isNotBlank()) { /* keep */ } }
            if (items.isEmpty()) {
                items += Tab(url, title)
                index = 0
            } else {
                items.add(index + 1, Tab(url, title))
                index += 1
            }
            return items[index]
        }

        fun remember(url: String, title: String = "", scrollY: Int = 0) {
            val cur = current
            if (cur == null) {
                items += Tab(url, title, scrollY)
                index = 0
            } else {
                if (url.isNotBlank()) cur.url = url
                if (title.isNotBlank()) cur.title = title
                cur.scrollY = scrollY
            }
        }

        fun switchTo(i: Int): Tab? {
            if (i !in items.indices) return null
            index = i
            return items[i]
        }

        fun closeCurrent(): Tab? {
            if (items.isEmpty()) return null
            items.removeAt(index)
            if (items.isEmpty()) {
                index = 0
                return null
            }
            if (index >= items.size) index = items.size - 1
            return items[index]
        }

        fun clear() {
            items.clear()
            index = 0
        }
    }

    class ScrollMemory(private val limit: Int = 80) {
        private val map = LinkedHashMap<String, Int>()

        fun save(url: String?, y: Int) {
            val key = key(url) ?: return
            if (map.size >= limit) {
                val first = map.keys.first()
                map.remove(first)
            }
            map.remove(key)
            map[key] = y
        }

        fun get(url: String?): Int? = key(url)?.let { map[it] }

        private fun key(url: String?): String? {
            if (url.isNullOrBlank() || url == "about:blank") return null
            return url.substringBefore('#')
        }
    }

    fun isDpadMeta(content: String?): Boolean {
        if (content.isNullOrBlank()) return false
        return content.lowercase().split(' ', ',', ';', '\t', '\n')
            .map { it.trim() }
            .any { it == "dpad" }
    }

    fun looksLikeTvWebApp(metaName: String?, content: String?): Boolean {
        val name = metaName?.lowercase()?.trim() ?: return false
        if (name == "mhub") return isDpadMeta(content)
        if (name == "dpad" || name == "d-pad" || name == "dpad-navigation" || name == "tv-web-app" || name == "tv-capable") {
            val c = content?.lowercase()?.trim()
            return c == null || c.isEmpty() || c == "true" || c == "yes" || c == "1" || isDpadMeta(c)
        }
        return false
    }

    /**
     * Nach [EDGE_WAIT_MS]: Wenn sich weder Scrollsumme noch Fokus geändert haben,
     * der Druck keine Wiederholung war, kein Eingabefeld aktiv ist und die Seite
     * nicht selbst die Pfeiltasten will, gilt der obere Rand als erreicht.
     */
    fun shouldJumpToAddressBar(
        elapsedMs: Long,
        before: Probe,
        after: Probe,
        isRepeat: Boolean,
        dpadPage: Boolean,
    ): Boolean {
        if (dpadPage || isRepeat || before.inInput || after.inInput) return false
        if (elapsedMs < EDGE_WAIT_MS) return false
        return before.scroll == after.scroll && before.focus == after.focus
    }

    fun parseProbe(raw: String?): Probe {
        val s = jsString(raw)?.trim() ?: return Probe(0, "", false)
        val parts = s.split('|', limit = 3)
        val scroll = parts.getOrNull(0)?.toLongOrNull() ?: 0L
        val focus = parts.getOrNull(1).orEmpty()
        val input = parts.getOrNull(2) == "1"
        return Probe(scroll, focus, input)
    }

    fun parseHit(raw: String?): Hit? {
        val s = jsString(raw)?.trim() ?: return null
        if (s.isEmpty() || s == "none" || s == "null") return null
        val parts = s.split('\t')
        fun at(i: Int) = parts.getOrNull(i)?.takeIf { it.isNotBlank() && it != "null" }
        val hit = Hit(href = at(0), src = at(1), text = at(2))
        return if (hit.hasLink || hit.hasImage) hit else null
    }

    /** Einfache CSS-Farbe (#rgb, #rrggbb, rgb/rgba) nach ARGB. */
    fun parseColor(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val t = raw.trim().lowercase()
        if (t.startsWith("#")) {
            val h = t.drop(1)
            val v = when (h.length) {
                3 -> h.map { "$it$it" }.joinToString("")
                6 -> h
                8 -> h
                else -> return null
            }
            val n = v.toLongOrNull(16) ?: return null
            return if (v.length == 8) n.toInt() else (0xFF000000L or n).toInt()
        }
        val m = Regex("""rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)""").find(t) ?: return null
        val r = m.groupValues[1].toInt().coerceIn(0, 255)
        val g = m.groupValues[2].toInt().coerceIn(0, 255)
        val b = m.groupValues[3].toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** Dateiname aus Content-Disposition, sonst letztes Pfadstück der URL. */
    fun downloadName(disposition: String?, url: String?, mime: String?): String {
        disposition?.let {
            Regex("""filename\*?=(?:UTF-8''|")?([^\";]+)""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.getOrNull(1)
                ?.trim('"', '\'', ' ')
                ?.let { name -> if (name.isNotBlank()) return name }
        }
        val path = url?.substringBefore('?')?.substringAfterLast('/')
        if (!path.isNullOrBlank()) return path
        return when {
            mime?.startsWith("image/") == true -> "bild"
            mime?.startsWith("video/") == true -> "video"
            mime?.startsWith("audio/") == true -> "audio"
            else -> "download"
        }
    }

    /** Ergebnis von evaluateJavascript (JSON-String) zurück in Klartext. */
    fun jsString(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "null") return null
        val t = raw.trim()
        if (!t.startsWith('"')) return t
        val sb = StringBuilder()
        var i = 1
        while (i < t.length) {
            val ch = t[i]
            if (ch == '"') break
            if (ch == '\\' && i + 1 < t.length) {
                when (val n = t[i + 1]) {
                    'n' -> { sb.append('\n'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    '"' -> { sb.append('"'); i += 2 }
                    '\\' -> { sb.append('\\'); i += 2 }
                    '/' -> { sb.append('/'); i += 2 }
                    'u' -> {
                        if (i + 5 < t.length) {
                            val hex = t.substring(i + 2, i + 6)
                            sb.append(hex.toIntOrNull(16)?.toChar() ?: n)
                            i += 6
                        } else {
                            sb.append(n); i += 2
                        }
                    }
                    else -> { sb.append(n); i += 2 }
                }
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }

    /**
     * Leistenfarbe aus der Seitenfarbe: zu helle Töne werden abgedunkelt,
     * damit helle Schrift lesbar bleibt.
     */
    fun toolbarColor(page: Int?, fallback: Int): Int {
        val c = page ?: return fallback
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val luma = 0.299 * r + 0.587 * g + 0.114 * b
        if (luma <= 180) return (0xFF shl 24) or (c and 0x00FFFFFF)
        val d = 0.45
        val nr = (r * d).toInt().coerceIn(0, 255)
        val ng = (g * d).toInt().coerceIn(0, 255)
        val nb = (b * d).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }
}
