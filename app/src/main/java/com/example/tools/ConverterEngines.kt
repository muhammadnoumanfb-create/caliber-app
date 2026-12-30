package com.example.tools

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

object ConverterEngines {

    fun convertBase(value: String, fromBase: Int): Result<Map<Int, String>> = runCatching {
        val clean = value.trim().removePrefix("0x").removePrefix("0X").removePrefix("0b").removePrefix("0B")
        require(clean.isNotEmpty()) { "Enter a number" }
        val big = BigInteger(clean, fromBase.coerceIn(2, 36))
        mapOf(
            2 to big.toString(2),
            8 to big.toString(8),
            10 to big.toString(10),
            16 to big.toString(16).uppercase(),
            32 to big.toString(32).uppercase(),
            36 to big.toString(36).uppercase(),
        )
    }

    fun convertToCustomBase(value: String, fromBase: Int, toBase: Int): Result<String> = runCatching {
        val big = BigInteger(value.trim(), fromBase.coerceIn(2, 36))
        big.toString(toBase.coerceIn(2, 36)).uppercase()
    }

    private val romanPairs = listOf(
        1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
        100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
        10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I"
    )

    fun arabicToRoman(num: Int): Result<String> = runCatching {
        require(num in 1..3999) { "Number must be between 1 and 3999" }
        var n = num
        buildString {
            for ((value, symbol) in romanPairs) {
                while (n >= value) {
                    append(symbol)
                    n -= value
                }
            }
        }
    }

    fun romanToArabic(roman: String): Result<Int> = runCatching {
        val s = roman.trim().uppercase()
        require(s.isNotEmpty()) { "Enter a Roman numeral" }
        val map = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000)
        var total = 0
        var prev = 0
        for (i in s.length - 1 downTo 0) {
            val v = map[s[i]] ?: throw IllegalArgumentException("Invalid character: ${s[i]}")
            total = if (v < prev) total - v else total + v
            prev = v
        }
        require(total in 1..3999 && arabicToRoman(total).getOrNull() == s) { "Invalid Roman numeral syntax" }
        total
    }

    fun encodeBase64(input: String, urlSafe: Boolean): String {
        val flags = if (urlSafe) Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING else Base64.NO_WRAP
        return Base64.encodeToString(input.toByteArray(Charsets.UTF_8), flags)
    }

    fun decodeBase64(input: String, urlSafe: Boolean): Result<String> = runCatching {
        val flags = if (urlSafe) Base64.URL_SAFE or Base64.NO_PADDING else Base64.DEFAULT
        String(Base64.decode(input.trim(), flags), Charsets.UTF_8)
    }

    // Color conversions
    data class ColorDetails(
        val r: Int, val g: Int, val b: Int,
        val hex: String,
        val rgb: String,
        val hsl: String,
        val hsv: String,
        val cmyk: String,
        val androidColor: String,
    )

    fun parseHexColor(hexInput: String): Result<ColorDetails> = runCatching {
        val clean = hexInput.trim().removePrefix("#")
        val normalized = when (clean.length) {
            3 -> "${clean[0]}${clean[0]}${clean[1]}${clean[1]}${clean[2]}${clean[2]}"
            6 -> clean
            8 -> clean.substring(2)
            else -> throw IllegalArgumentException("Use #RGB or #RRGGBB format")
        }
        val r = normalized.substring(0, 2).toInt(16)
        val g = normalized.substring(2, 4).toInt(16)
        val b = normalized.substring(4, 6).toInt(16)
        fromRgb(r, g, b)
    }

    fun fromRgb(r: Int, g: Int, b: Int): ColorDetails {
        val rr = r.coerceIn(0, 255)
        val gg = g.coerceIn(0, 255)
        val bb = b.coerceIn(0, 255)
        val rf = rr / 255.0
        val gf = gg / 255.0
        val bf = bb / 255.0
        val maxC = max(rf, max(gf, bf))
        val minC = min(rf, min(gf, bf))
        val delta = maxC - minC

        val h = when {
            delta == 0.0 -> 0.0
            maxC == rf -> 60.0 * (((gf - bf) / delta) % 6.0)
            maxC == gf -> 60.0 * (((bf - rf) / delta) + 2.0)
            else -> 60.0 * (((rf - gf) / delta) + 4.0)
        }.let { if (it < 0) it + 360.0 else it }

        val l = (maxC + minC) / 2.0
        val sHsl = if (delta == 0.0) 0.0 else delta / (1.0 - abs(2.0 * l - 1.0))
        val sHsv = if (maxC == 0.0) 0.0 else delta / maxC

        val k = 1.0 - maxC
        val c = if (k >= 1.0) 0.0 else (1.0 - rf - k) / (1.0 - k)
        val m = if (k >= 1.0) 0.0 else (1.0 - gf - k) / (1.0 - k)
        val y = if (k >= 1.0) 0.0 else (1.0 - bf - k) / (1.0 - k)

        val hex = "#%02X%02X%02X".format(rr, gg, bb)
        return ColorDetails(
            r = rr, g = gg, b = bb,
            hex = hex,
            rgb = "rgb($rr, $gg, $bb)",
            hsl = "hsl(${h.roundToInt()}, ${(sHsl * 100).roundToInt()}%, ${(l * 100).roundToInt()}%)",
            hsv = "hsv(${h.roundToInt()}, ${(sHsv * 100).roundToInt()}%, ${(maxC * 100).roundToInt()}%)",
            cmyk = "cmyk(${(c * 100).roundToInt()}%, ${(m * 100).roundToInt()}%, ${(y * 100).roundToInt()}%, ${(k * 100).roundToInt()}%)",
            androidColor = "Color(0xFF%02X%02X%02X)".format(rr, gg, bb)
        )
    }

    fun wcagContrastRatio(c1: ColorDetails, c2: ColorDetails): Double {
        fun lum(c: ColorDetails): Double {
            fun ch(v: Int): Double {
                val s = v / 255.0
                return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * ch(c.r) + 0.7152 * ch(c.g) + 0.0722 * ch(c.b)
        }
        val l1 = lum(c1)
        val l2 = lum(c2)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    // Case converter
    fun tokenizeWords(input: String): List<String> {
        return input
            .replace(Regex("([a-z0-9])([A-Z])"), "$1 $2")
            .replace(Regex("[_\\-./]+"), " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
    }

    fun convertCases(input: String): Map<String, String> {
        if (input.isBlank()) return emptyMap()
        val words = tokenizeWords(input)
        val lowerWords = words.map { it.lowercase() }
        return linkedMapOf(
            "lowercase" to input.lowercase(),
            "UPPERCASE" to input.uppercase(),
            "camelCase" to lowerWords.mapIndexed { i, w ->
                if (i == 0) w else w.replaceFirstChar { it.uppercase() }
            }.joinToString(""),
            "PascalCase" to lowerWords.joinToString("") { w -> w.replaceFirstChar { it.uppercase() } },
            "snake_case" to lowerWords.joinToString("_"),
            "CONSTANT_CASE" to lowerWords.joinToString("_") { it.uppercase() },
            "kebab-case" to lowerWords.joinToString("-"),
            "Train-Case" to lowerWords.joinToString("-") { w -> w.replaceFirstChar { it.uppercase() } },
            "Title Case" to lowerWords.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } },
            "Sentence case" to lowerWords.joinToString(" ").replaceFirstChar { it.uppercase() },
            "dot.case" to lowerWords.joinToString("."),
            "path/case" to lowerWords.joinToString("/"),
            "aLtErNaTiNg" to input.mapIndexed { i, c -> if (i % 2 == 0) c.lowercaseChar() else c.uppercaseChar() }.joinToString("")
        )
    }

    private val natoMap = mapOf(
        'A' to "Alfa", 'B' to "Bravo", 'C' to "Charlie", 'D' to "Delta", 'E' to "Echo",
        'F' to "Foxtrot", 'G' to "Golf", 'H' to "Hotel", 'I' to "India", 'J' to "Juliett",
        'K' to "Kilo", 'L' to "Lima", 'M' to "Mike", 'N' to "November", 'O' to "Oscar",
        'P' to "Papa", 'Q' to "Quebec", 'R' to "Romeo", 'S' to "Sierra", 'T' to "Tango",
        'U' to "Uniform", 'V' to "Victor", 'W' to "Whiskey", 'X' to "X-ray", 'Y' to "Yankee",
        'Z' to "Zulu", '0' to "Zero", '1' to "One", '2' to "Two", '3' to "Three",
        '4' to "Four", '5' to "Five", '6' to "Six", '7' to "Seven", '8' to "Eight", '9' to "Nine"
    )

    fun textToNato(input: String): String =
        input.uppercase().mapNotNull { ch ->
            when {
                ch == ' ' -> "/"
                natoMap.containsKey(ch) -> natoMap[ch]
                else -> ch.toString()
            }
        }.joinToString(" ")

    fun textToBinary(input: String): String =
        input.toByteArray(Charsets.UTF_8).joinToString(" ") {
            Integer.toBinaryString(it.toInt() and 0xFF).padStart(8, '0')
        }

    fun binaryToText(binary: String): Result<String> = runCatching {
        val clean = binary.trim().split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
        val bytes = if (clean.size == 1 && clean[0].length >= 8 && clean[0].length % 8 == 0) {
            clean[0].chunked(8).map { it.toInt(2).toByte() }.toByteArray()
        } else {
            clean.map { it.toInt(2).toByte() }.toByteArray()
        }
        String(bytes, Charsets.UTF_8)
    }

    fun textToUnicodeFormats(input: String): Map<String, String> {
        if (input.isEmpty()) return emptyMap()
        val codePoints = mutableListOf<Int>()
        var i = 0
        while (i < input.length) {
            val cp = input.codePointAt(i)
            codePoints.add(cp)
            i += Character.charCount(cp)
        }
        return linkedMapOf(
            "Code Points" to codePoints.joinToString(" ") { "U+%04X".format(it) },
            "JS / Java \\u" to input.toCharArray().joinToString("") { "\\u%04x".format(it.code) },
            "HTML Hex" to codePoints.joinToString("") { "&#x%X;".format(it) },
            "HTML Decimal" to codePoints.joinToString("") { "&#%d;".format(it) },
            "CSS Escape" to codePoints.joinToString(" ") { "\\%X".format(it) },
        )
    }

    fun formatTimestampFormats(epochMs: Long): Map<String, String> {
        val date = Date(epochMs)
        val isoUtc = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val rfc = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US)
        val local = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.getDefault())
        val sql = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val diffSec = (epochMs - System.currentTimeMillis()) / 1000L
        val relative = when {
            abs(diffSec) < 5 -> "Just now"
            diffSec > 0 -> "in ${CryptoEngines.formatDurationSeconds(diffSec.toDouble())}"
            else -> "${CryptoEngines.formatDurationSeconds(abs(diffSec).toDouble())} ago"
        }
        return linkedMapOf(
            "Unix Seconds" to (epochMs / 1000L).toString(),
            "Unix Milliseconds" to epochMs.toString(),
            "ISO 8601 (UTC)" to isoUtc.format(date),
            "Local Time" to local.format(date),
            "RFC 2822" to rfc.format(date),
            "SQL DateTime" to sql.format(date),
            "Relative" to relative
        )
    }

    fun parseFlexibleDate(input: String): Result<Long> = runCatching {
        val t = input.trim()
        require(t.isNotEmpty()) { "Enter timestamp or ISO date" }
        t.toLongOrNull()?.let { n ->
            return@runCatching if (abs(n) < 10_000_000_000L) n * 1000L else n
        }
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'" to TimeZone.getTimeZone("UTC"),
            "yyyy-MM-dd'T'HH:mm:ss'Z'" to TimeZone.getTimeZone("UTC"),
            "yyyy-MM-dd'T'HH:mm:ss" to TimeZone.getDefault(),
            "yyyy-MM-dd HH:mm:ss" to TimeZone.getDefault(),
            "yyyy-MM-dd" to TimeZone.getDefault(),
            "EEE, dd MMM yyyy HH:mm:ss Z" to TimeZone.getTimeZone("UTC")
        )
        for ((pat, tz) in patterns) {
            runCatching {
                val sdf = SimpleDateFormat(pat, Locale.US).apply { timeZone = tz; isLenient = false }
                return@runCatching sdf.parse(t)!!.time
            }
        }
        throw IllegalArgumentException("Unrecognized date format. Try Unix seconds or 2026-12-29T10:00:00Z")
    }

    // JSON -> YAML / TOML / XML / CSV
    fun jsonToYaml(jsonStr: String): Result<String> = runCatching {
        val trimmed = jsonStr.trim()
        val parsed: Any = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
        renderYaml(parsed, 0).trimEnd()
    }

    private fun renderYaml(node: Any?, indent: Int): String {
        val pad = "  ".repeat(indent)
        return when (node) {
            null, JSONObject.NULL -> "null"
            is Boolean, is Number -> node.toString()
            is String -> if (node.contains(":") || node.contains("#") || node.contains("\n") || node.isEmpty()) {
                "\"${node.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")}\""
            } else node
            is JSONObject -> {
                if (node.length() == 0) return "{}"
                buildString {
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = node.get(k)
                        if (v is JSONObject || v is JSONArray) {
                            append("$pad$k:\n${renderYaml(v, indent + 1)}\n")
                        } else {
                            append("$pad$k: ${renderYaml(v, indent)}\n")
                        }
                    }
                }.trimEnd()
            }
            is JSONArray -> {
                if (node.length() == 0) return "[]"
                buildString {
                    for (i in 0 until node.length()) {
                        val v = node.get(i)
                        if (v is JSONObject || v is JSONArray) {
                            append("$pad-\n${renderYaml(v, indent + 1)}\n")
                        } else {
                            append("$pad- ${renderYaml(v, indent)}\n")
                        }
                    }
                }.trimEnd()
            }
            else -> node.toString()
        }
    }

    fun jsonToToml(jsonStr: String): Result<String> = runCatching {
        val obj = JSONObject(jsonStr.trim())
        val scalars = StringBuilder()
        val tables = StringBuilder()
        fun formatVal(v: Any?): String = when (v) {
            null, JSONObject.NULL -> "\"\""
            is Boolean, is Number -> v.toString()
            is String -> "\"${v.replace("\\", "\\\\").replace("\"", "\\\"")}\""
            is JSONArray -> "[" + (0 until v.length()).joinToString(", ") { formatVal(v.get(it)) } + "]"
            else -> "\"$v\""
        }
        fun walk(prefix: String, cur: JSONObject) {
            val localScalars = StringBuilder()
            val nested = mutableListOf<Pair<String, JSONObject>>()
            val keys = cur.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = cur.get(k)
                if (v is JSONObject) {
                    nested.add(k to v)
                } else {
                    localScalars.append("$k = ${formatVal(v)}\n")
                }
            }
            if (prefix.isEmpty()) scalars.append(localScalars)
            else tables.append("[$prefix]\n$localScalars\n")
            nested.forEach { (k, child) ->
                val next = if (prefix.isEmpty()) k else "$prefix.$k"
                walk(next, child)
            }
        }
        walk("", obj)
        (scalars.toString() + (if (scalars.isNotEmpty() && tables.isNotEmpty()) "\n" else "") + tables.toString()).trimEnd()
    }

    fun jsonToXml(jsonStr: String): Result<String> = runCatching {
        val trimmed = jsonStr.trim()
        val root: Any = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + renderXml("root", root, 0).trimEnd()
    }

    private fun renderXml(tag: String, node: Any?, indent: Int): String {
        val pad = "  ".repeat(indent)
        val safeTag = tag.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifEmpty { "item" }
        return when (node) {
            null, JSONObject.NULL -> "$pad<$safeTag />\n"
            is JSONObject -> {
                val sb = StringBuilder("$pad<$safeTag>\n")
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    sb.append(renderXml(k, node.get(k), indent + 1))
                }
                sb.append("$pad</$safeTag>\n")
                sb.toString()
            }
            is JSONArray -> {
                val sb = StringBuilder("$pad<$safeTag>\n")
                for (i in 0 until node.length()) {
                    sb.append(renderXml("item", node.get(i), indent + 1))
                }
                sb.append("$pad</$safeTag>\n")
                sb.toString()
            }
            else -> {
                val esc = node.toString().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                "$pad<$safeTag>$esc</$safeTag>\n"
            }
        }
    }

    fun jsonToCsv(jsonStr: String): Result<String> = runCatching {
        val arr = JSONArray(jsonStr.trim())
        if (arr.length() == 0) return@runCatching ""
        val headers = linkedSetOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val keys = obj.keys()
            while (keys.hasNext()) headers.add(keys.next())
        }
        val headerList = headers.toList()
        fun esc(s: String): String =
            if (s.contains(",") || s.contains("\"") || s.contains("\n")) "\"${s.replace("\"", "\"\"")}\"" else s
        val sb = StringBuilder(headerList.joinToString(",") { esc(it) } + "\n")
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            sb.append(headerList.joinToString(",") { h -> esc(if (obj.has(h) && !obj.isNull(h)) obj.get(h).toString() else "") } + "\n")
        }
        sb.toString().trimEnd()
    }

    fun yamlSimpleToJson(yaml: String): Result<String> = runCatching {
        val obj = JSONObject()
        yaml.lines().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val idx = line.indexOf(':')
            if (idx > 0) {
                val k = line.substring(0, idx).trim()
                val v = line.substring(idx + 1).trim().trim('"')
                val parsed: Any = when {
                    v.equals("true", true) -> true
                    v.equals("false", true) -> false
                    v.equals("null", true) -> JSONObject.NULL
                    v.toLongOrNull() != null -> v.toLong()
                    v.toDoubleOrNull() != null -> v.toDouble()
                    else -> v
                }
                obj.put(k, parsed)
            }
        }
        obj.toString(2)
    }

    fun transformList(
        input: String,
        trim: Boolean,
        removeEmpty: Boolean,
        deduplicate: Boolean,
        sortMode: Int, // 0=none, 1=asc, 2=desc, 3=reverse
        lowercase: Boolean,
        prefix: String,
        suffix: String,
        separator: String,
    ): String {
        var items = input.split(Regex("\\r?\\n"))
        if (trim) items = items.map { it.trim() }
        if (removeEmpty) items = items.filter { it.isNotEmpty() }
        if (lowercase) items = items.map { it.lowercase() }
        if (deduplicate) items = items.distinct()
        items = when (sortMode) {
            1 -> items.sortedBy { it.lowercase() }
            2 -> items.sortedByDescending { it.lowercase() }
            3 -> items.reversed()
            else -> items
        }
        return items.joinToString(separator) { "$prefix$it$suffix" }
    }
}
