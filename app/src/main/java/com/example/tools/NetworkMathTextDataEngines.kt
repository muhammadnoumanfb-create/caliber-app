package com.example.tools

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.math.BigInteger
import java.security.SecureRandom
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object NetworkMathTextDataEngines {
    private val random = SecureRandom()

    // === IPv4 Utilities ===
    data class SubnetInfo(
        val cidr: String,
        val network: String,
        val broadcast: String,
        val mask: String,
        val wildcard: String,
        val firstHost: String,
        val lastHost: String,
        val totalHosts: Long,
        val usableHosts: Long,
        val ipClass: String,
        val isPrivate: Boolean,
        val binaryIp: String,
    )

    private fun ipToLong(ip: String): Long {
        val parts = ip.trim().split(".")
        require(parts.size == 4) { "Invalid IPv4 format" }
        var res = 0L
        parts.forEach { p ->
            val v = p.toInt()
            require(v in 0..255) { "Octet $v out of range 0–255" }
            res = (res shl 8) or v.toLong()
        }
        return res
    }

    private fun longToIp(n: Long): String =
        "${(n ushr 24) and 0xFF}.${(n ushr 16) and 0xFF}.${(n ushr 8) and 0xFF}.${n and 0xFF}"

    fun calculateSubnet(cidrInput: String): Result<SubnetInfo> = runCatching {
        val parts = cidrInput.trim().split("/")
        val ipLong = ipToLong(parts[0])
        val prefix = if (parts.size == 2) parts[1].toInt() else 24
        require(prefix in 0..32) { "CIDR prefix must be 0–32" }
        val maskLong = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        val wildcardLong = maskLong.inv() and 0xFFFFFFFFL
        val networkLong = ipLong and maskLong
        val broadcastLong = networkLong or wildcardLong
        val total = 1L shl (32 - prefix).coerceAtMost(32)
        val usable = if (prefix >= 31) total else (total - 2).coerceAtLeast(0)
        val firstHost = if (prefix >= 31) networkLong else networkLong + 1
        val lastHost = if (prefix >= 31) broadcastLong else broadcastLong - 1
        val firstOctet = ((networkLong ushr 24) and 0xFF).toInt()
        val secondOctet = ((networkLong ushr 16) and 0xFF).toInt()
        val ipClass = when {
            firstOctet < 128 -> "Class A"
            firstOctet < 192 -> "Class B"
            firstOctet < 224 -> "Class C"
            firstOctet < 240 -> "Class D (Multicast)"
            else -> "Class E (Reserved)"
        }
        val isPrivate = firstOctet == 10 ||
            (firstOctet == 172 && secondOctet in 16..31) ||
            (firstOctet == 192 && secondOctet == 168) ||
            firstOctet == 127
        val bin = listOf(24, 16, 8, 0).joinToString(".") { shift ->
            Integer.toBinaryString(((ipLong ushr shift) and 0xFF).toInt()).padStart(8, '0')
        }
        SubnetInfo(
            cidr = "${longToIp(networkLong)}/$prefix",
            network = longToIp(networkLong),
            broadcast = longToIp(broadcastLong),
            mask = longToIp(maskLong),
            wildcard = longToIp(wildcardLong),
            firstHost = longToIp(firstHost),
            lastHost = longToIp(lastHost),
            totalHosts = total,
            usableHosts = usable,
            ipClass = ipClass,
            isPrivate = isPrivate,
            binaryIp = bin
        )
    }

    fun convertIpv4(ip: String): Result<Map<String, String>> = runCatching {
        val n = ipToLong(ip)
        val hex = "%08X".format(n)
        val bin = listOf(24, 16, 8, 0).joinToString(".") { s ->
            Integer.toBinaryString(((n ushr s) and 0xFF).toInt()).padStart(8, '0')
        }
        val ipv6Mapped = "::ffff:${hex.substring(0, 4).lowercase()}:${hex.substring(4, 8).lowercase()}"
        linkedMapOf(
            "Dotted Decimal" to longToIp(n),
            "32-bit Decimal" to n.toString(),
            "Hexadecimal" to "0x$hex",
            "Binary" to bin,
            "IPv6 Mapped" to ipv6Mapped,
        )
    }

    fun expandIpv4RangeToCidrs(startIp: String, endIp: String): Result<List<String>> = runCatching {
        var start = ipToLong(startIp)
        val end = ipToLong(endIp)
        require(start <= end) { "Start IP must be ≤ End IP" }
        val cidrs = mutableListOf<String>()
        while (start <= end) {
            var maxSize = 32
            while (maxSize > 0) {
                val mask = (0xFFFFFFFFL shl (32 - (maxSize - 1))) and 0xFFFFFFFFL
                if ((start and mask) != start) break
                maxSize--
            }
            val remaining = end - start + 1
            var diffBits = 32
            var cap = 1L
            while (diffBits > 0 && cap * 2 <= remaining) {
                cap *= 2
                diffBits--
            }
            val chosen = maxOf(maxSize, diffBits)
            cidrs.add("${longToIp(start)}/$chosen")
            start += 1L shl (32 - chosen)
        }
        cidrs
    }

    fun generateIpv6Ula(): Map<String, String> {
        val globalId = ByteArray(5).also { random.nextBytes(it) }
        val gHex = globalId.joinToString("") { "%02x".format(it) }
        val prefix = "fd${gHex.substring(0, 2)}:${gHex.substring(2, 6)}:${gHex.substring(6, 10)}"
        return linkedMapOf(
            "IPv6 ULA Prefix" to "$prefix::/48",
            "First Subnet (/64)" to "$prefix:0::/64",
            "Second Subnet (/64)" to "$prefix:1::/64",
            "Gateway Example" to "$prefix::1",
        )
    }

    fun generateMacAddresses(count: Int, prefix: String, separator: String, uppercase: Boolean): List<String> {
        val cleanPrefix = prefix.replace(Regex("[^0-9a-fA-F]"), "").take(10)
        return List(count.coerceIn(1, 50)) {
            val nibbles = StringBuilder(cleanPrefix)
            while (nibbles.length < 12) {
                val v = random.nextInt(16)
                nibbles.append(Integer.toHexString(if (nibbles.length == 1) v and 0xFE else v))
            }
            val octets = nibbles.toString().chunked(2)
            val joined = if (separator == ".") octets.chunked(2).joinToString(".") { it.joinToString("") }
            else octets.joinToString(separator)
            if (uppercase) joined.uppercase() else joined.lowercase()
        }
    }

    val ouiDatabase = mapOf(
        "00:1A:2B" to "Ayecom Technology / Cisco",
        "00:03:93" to "Apple, Inc.",
        "3C:22:FB" to "Apple, Inc.",
        "A4:83:E7" to "Apple, Inc.",
        "F0:18:98" to "Apple, Inc.",
        "DC:A6:32" to "Raspberry Pi Trading Ltd",
        "B8:27:EB" to "Raspberry Pi Foundation",
        "E4:5F:01" to "Raspberry Pi Trading Ltd",
        "28:CD:C1" to "Raspberry Pi Trading Ltd",
        "00:1B:63" to "Apple, Inc.",
        "00:50:56" to "VMware, Inc.",
        "00:0C:29" to "VMware, Inc.",
        "08:00:27" to "Oracle VirtualBox",
        "52:54:00" to "QEMU / KVM Virtual NIC",
        "00:15:5D" to "Microsoft Hyper-V",
        "AC:BC:32" to "Apple, Inc.",
        "24:0A:C4" to "Espressif Inc. (ESP32)",
        "30:AE:A4" to "Espressif Inc. (ESP32)",
        "84:CC:A8" to "Espressif Inc. (ESP8266/32)",
        "F4:CF:A2" to "Espressif Inc.",
        "00:1C:B3" to "Apple, Inc.",
        "74:AC:B9" to "Ubiquiti Inc.",
        "FC:EC:DA" to "Ubiquiti Inc.",
        "00:17:88" to "Philips Lighting (Hue)",
        "3C:5A:B4" to "Google, Inc.",
        "F4:F5:D8" to "Google, Inc.",
        "D8:6C:63" to "Google, Inc.",
        "00:1E:C2" to "Apple, Inc.",
        "10:BF:48" to "ASUSTeK Computer",
        "00:1A:A0" to "Dell Inc.",
        "D4:BE:D9" to "Dell Inc.",
        "00:23:24" to "G-PRO / Intel",
        "8C:85:90" to "Apple, Inc.",
        "BC:D0:74" to "Apple, Inc.",
        "CC:20:E8" to "Apple, Inc.",
        "00:0E:C6" to "ASIX Electronics",
        "C8:69:CD" to "Apple, Inc.",
        "60:03:08" to "Apple, Inc.",
        "34:AB:37" to "Apple, Inc.",
        "00:11:32" to "Synology Incorporated",
        "18:E8:29" to "Ubiquiti Inc.",
        "00:04:4B" to "NVIDIA Corporation",
        "70:85:C2" to "ASRock Incorporation",
        "00:25:90" to "Super Micro Computer",
        "38:F9:D3" to "Apple, Inc.",
        "D0:7E:35" to "Intel Corporate",
        "A0:36:9F" to "Intel Corporate",
        "00:1F:3A" to "Hon Hai Precision (Foxconn)",
        "50:C7:BF" to "TP-Link Technologies",
        "C0:25:E9" to "TP-Link Technologies",
        "00:26:B9" to "Dell Inc.",
        "EC:F4:BB" to "Dell Inc.",
        "2C:F0:5D" to "Micro-Star Intl (MSI)",
        "00:1D:7D" to "Giga-Byte Technology",
        "B4:2E:99" to "Giga-Byte Technology",
        "68:37:E9" to "Amazon Technologies",
        "F0:D2:F1" to "Amazon Technologies",
        "44:65:0D" to "Amazon Technologies",
        "7C:D9:5C" to "Google, Inc.",
        "54:60:09" to "Google, Inc.",
        "00:16:3E" to "Xensource / Xen Virtual",
    )

    fun lookupMacVendor(mac: String): String {
        val hex = mac.uppercase().replace(Regex("[^0-9A-F]"), "")
        if (hex.length < 6) return "Enter at least 6 hex digits (e.g. DC:A6:32)"
        val oui = "${hex.substring(0, 2)}:${hex.substring(2, 4)}:${hex.substring(4, 6)}"
        return ouiDatabase[oui] ?: "No offline match for prefix $oui (locally administered if 2nd hex char is 2/6/A/E)"
    }

    // === Real Recursive-Descent Math Evaluator ===
    fun evaluateExpression(expr: String): Result<Double> = runCatching {
        val s = expr.replace("×", "*").replace("÷", "/").replace("−", "-").replace(" ", "")
        require(s.isNotEmpty()) { "Enter an expression" }
        object {
            var pos = -1
            var ch = 0
            fun nextChar() { ch = if (++pos < s.length) s[pos].code else -1 }
            fun eat(c: Int): Boolean {
                if (ch == c) { nextChar(); return true }
                return false
            }
            fun parse(): Double {
                nextChar()
                val x = parseExpression()
                if (pos < s.length) throw IllegalArgumentException("Unexpected: '${ch.toChar()}'")
                return x
            }
            fun parseExpression(): Double {
                var x = parseTerm()
                while (true) {
                    x = when {
                        eat('+'.code) -> x + parseTerm()
                        eat('-'.code) -> x - parseTerm()
                        else -> return x
                    }
                }
            }
            fun parseTerm(): Double {
                var x = parseFactor()
                while (true) {
                    x = when {
                        eat('*'.code) -> x * parseFactor()
                        eat('/'.code) -> x / parseFactor()
                        eat('%'.code) -> x % parseFactor()
                        else -> return x
                    }
                }
            }
            fun parseFactor(): Double {
                if (eat('+'.code)) return parseFactor()
                if (eat('-'.code)) return -parseFactor()
                var x: Double
                val startPos = pos
                when {
                    eat('('.code) -> {
                        x = parseExpression()
                        if (!eat(')'.code)) throw IllegalArgumentException("Missing ')'")
                    }
                    ch in '0'.code..'9'.code || ch == '.'.code -> {
                        while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                        x = s.substring(startPos, pos).toDouble()
                    }
                    ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code -> {
                        while (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code) nextChar()
                        val name = s.substring(startPos, pos).lowercase()
                        x = when (name) {
                            "pi" -> Math.PI
                            "e" -> Math.E
                            else -> {
                                val arg = parseFactor()
                                when (name) {
                                    "sqrt" -> sqrt(arg)
                                    "sin" -> sin(Math.toRadians(arg))
                                    "cos" -> cos(Math.toRadians(arg))
                                    "tan" -> tan(Math.toRadians(arg))
                                    "ln" -> ln(arg)
                                    "log" -> log10(arg)
                                    "abs" -> abs(arg)
                                    else -> throw IllegalArgumentException("Unknown function: $name")
                                }
                            }
                        }
                    }
                    else -> throw IllegalArgumentException("Unexpected character: '${ch.toChar()}'")
                }
                if (eat('^'.code)) x = x.pow(parseFactor())
                return x
            }
        }.parse()
    }

    // === Temperature & Units ===
    fun convertTemperaturesFromCelsius(c: Double): Map<String, String> = linkedMapOf(
        "Celsius (°C)" to "%.2f °C".format(c),
        "Fahrenheit (°F)" to "%.2f °F".format(c * 9.0 / 5.0 + 32.0),
        "Kelvin (K)" to "%.2f K".format(c + 273.15),
        "Rankine (°R)" to "%.2f °R".format((c + 273.15) * 9.0 / 5.0),
        "Newton (°N)" to "%.2f °N".format(c * 33.0 / 100.0),
        "Réaumur (°Ré)" to "%.2f °Ré".format(c * 4.0 / 5.0),
    )

    val unitGroups: Map<String, Map<String, Double>> = linkedMapOf(
        "Length" to linkedMapOf(
            "Meter (m)" to 1.0,
            "Kilometer (km)" to 1000.0,
            "Centimeter (cm)" to 0.01,
            "Millimeter (mm)" to 0.001,
            "Inch (in)" to 0.0254,
            "Foot (ft)" to 0.3048,
            "Yard (yd)" to 0.9144,
            "Mile (mi)" to 1609.344,
        ),
        "Data Storage" to linkedMapOf(
            "Byte (B)" to 1.0,
            "Kilobyte (KB)" to 1000.0,
            "Megabyte (MB)" to 1_000_000.0,
            "Gigabyte (GB)" to 1_000_000_000.0,
            "Terabyte (TB)" to 1_000_000_000_000.0,
            "Kibibyte (KiB)" to 1024.0,
            "Mebibyte (MiB)" to 1024.0 * 1024.0,
            "Gibibyte (GiB)" to 1024.0 * 1024.0 * 1024.0,
        ),
        "Mass" to linkedMapOf(
            "Gram (g)" to 1.0,
            "Kilogram (kg)" to 1000.0,
            "Milligram (mg)" to 0.001,
            "Metric Ton (t)" to 1_000_000.0,
            "Ounce (oz)" to 28.3495,
            "Pound (lb)" to 453.5924,
        ),
        "Speed" to linkedMapOf(
            "m/s" to 1.0,
            "km/h" to 1.0 / 3.6,
            "mph" to 0.44704,
            "knot" to 0.514444,
        ),
        "Time" to linkedMapOf(
            "Millisecond (ms)" to 0.001,
            "Second (s)" to 1.0,
            "Minute (min)" to 60.0,
            "Hour (h)" to 3600.0,
            "Day (d)" to 86400.0,
            "Week (wk)" to 604800.0,
        ),
        "Pressure" to linkedMapOf(
            "Pascal (Pa)" to 1.0,
            "kPa" to 1000.0,
            "Bar" to 100_000.0,
            "ATM" to 101_325.0,
            "PSI" to 6894.757,
        )
    )

    // === Lorem Ipsum ===
    private val loremWords = listOf(
        "lorem", "ipsum", "dolor", "sit", "amet", "consectetur", "adipiscing", "elit", "sed", "do",
        "eiusmod", "tempor", "incididunt", "ut", "labore", "et", "dolore", "magna", "aliqua", "enim",
        "ad", "minim", "veniam", "quis", "nostrud", "exercitation", "ullamco", "laboris", "nisi",
        "aliquip", "ex", "ea", "commodo", "consequat", "duis", "aute", "irure", "in", "reprehenderit",
        "voluptate", "velit", "esse", "cillum", "eu", "fugiat", "nulla", "pariatur", "excepteur",
        "sint", "occaecat", "cupidatat", "non", "proident", "sunt", "culpa", "qui", "officia",
        "deserunt", "mollit", "anim", "id", "est", "laborum"
    )

    fun generateLorem(count: Int, mode: String, startClassic: Boolean): String {
        fun sentence(first: Boolean): String {
            val len = 8 + random.nextInt(10)
            val ws = if (first && startClassic) {
                loremWords.take(8) + List((len - 8).coerceAtLeast(2)) { loremWords[random.nextInt(loremWords.size)] }
            } else {
                List(len) { loremWords[random.nextInt(loremWords.size)] }
            }
            return ws.joinToString(" ").replaceFirstChar { it.uppercase() } + "."
        }
        return when (mode) {
            "Words" -> {
                val list = MutableList(count.coerceIn(1, 200)) { i ->
                    if (startClassic && i < 8) loremWords[i] else loremWords[random.nextInt(loremWords.size)]
                }
                list.joinToString(" ")
            }
            "Sentences" -> (0 until count.coerceIn(1, 30)).joinToString(" ") { sentence(it == 0) }
            else -> (0 until count.coerceIn(1, 15)).joinToString("\n\n") { p ->
                (0 until (3 + random.nextInt(3))).joinToString(" ") { s -> sentence(p == 0 && s == 0) }
            }
        }
    }

    // === Text Diff (LCS line-by-line) ===
    enum class DiffType { SAME, ADDED, REMOVED }
    data class DiffLine(val type: DiffType, val text: String)

    fun computeLineDiff(original: String, modified: String): List<DiffLine> {
        val a = original.split(Regex("\\r?\\n"))
        val b = modified.split(Regex("\\r?\\n"))
        val n = a.size
        val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }
        val out = mutableListOf<DiffLine>()
        var i = 0; var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> { out.add(DiffLine(DiffType.SAME, a[i])); i++; j++ }
                dp[i + 1][j] >= dp[i][j + 1] -> { out.add(DiffLine(DiffType.REMOVED, a[i])); i++ }
                else -> { out.add(DiffLine(DiffType.ADDED, b[j])); j++ }
            }
        }
        while (i < n) out.add(DiffLine(DiffType.REMOVED, a[i++]))
        while (j < m) out.add(DiffLine(DiffType.ADDED, b[j++]))
        return out
    }

    fun slugify(input: String): String = input.trim().lowercase()
        .replace(Regex("[^a-z0-9\\s-]"), "")
        .replace(Regex("[\\s_-]+"), "-")
        .trim('-')

    fun numeronym(input: String): String = input.trim().split(Regex("\\s+")).joinToString(" ") { w ->
        if (w.length <= 3) w else "${w.first()}${w.length - 2}${w.last()}"
    }

    fun obfuscateString(input: String, keepFirst: Int, keepLast: Int, keepSpaces: Boolean, maskChar: Char): String {
        val len = input.length
        return input.mapIndexed { idx, c ->
            when {
                keepSpaces && c.isWhitespace() -> c
                idx < keepFirst || idx >= len - keepLast -> c
                else -> maskChar
            }
        }.joinToString("")
    }

    // === IBAN MOD-97 Validator ===
    private val ibanLengths = mapOf(
        "AD" to 24, "AE" to 23, "AL" to 28, "AT" to 20, "BE" to 16, "BG" to 22, "CH" to 21,
        "CY" to 28, "CZ" to 24, "DE" to 22, "DK" to 18, "EE" to 20, "ES" to 24, "FI" to 18,
        "FR" to 27, "GB" to 22, "GR" to 27, "HR" to 21, "HU" to 28, "IE" to 22, "IL" to 23,
        "IS" to 26, "IT" to 27, "LT" to 20, "LU" to 20, "LV" to 21, "MT" to 31, "NL" to 18,
        "NO" to 15, "PL" to 28, "PT" to 25, "RO" to 24, "SE" to 24, "SI" to 19, "SK" to 24, "TR" to 26
    )

    data class IbanResult(val valid: Boolean, val formatted: String, val country: String, val checkDigits: String, val bban: String, val note: String)

    fun validateIban(raw: String): IbanResult {
        val clean = raw.uppercase().replace(Regex("\\s+"), "")
        if (clean.length < 15) return IbanResult(false, clean, "", "", "", "Too short for IBAN")
        val country = clean.take(2)
        val check = clean.substring(2, 4)
        val bban = clean.substring(4)
        val expectedLen = ibanLengths[country]
        if (expectedLen != null && clean.length != expectedLen) {
            return IbanResult(false, clean.chunked(4).joinToString(" "), country, check, bban, "Expected $expectedLen chars for $country, got ${clean.length}")
        }
        val rearranged = bban + country + check
        val numeric = buildString {
            rearranged.forEach { c ->
                if (c.isDigit()) append(c)
                else if (c in 'A'..'Z') append(c - 'A' + 10)
                else return IbanResult(false, clean, country, check, bban, "Invalid character: $c")
            }
        }
        val mod = BigInteger(numeric).mod(BigInteger.valueOf(97)).toInt()
        val ok = mod == 1
        return IbanResult(
            valid = ok,
            formatted = clean.chunked(4).joinToString(" "),
            country = country,
            checkDigits = check,
            bban = bban,
            note = if (ok) "Valid ISO 13616 MOD-97 checksum" else "Checksum failed (remainder $mod, expected 1)"
        )
    }

    val wellKnownPorts = listOf(
        20 to "FTP Data", 21 to "FTP Control", 22 to "SSH", 23 to "Telnet", 25 to "SMTP",
        53 to "DNS", 67 to "DHCP Server", 80 to "HTTP", 110 to "POP3", 123 to "NTP",
        143 to "IMAP", 443 to "HTTPS", 465 to "SMTPS", 587 to "SMTP Submission",
        993 to "IMAPS", 1433 to "MS SQL", 1521 to "Oracle DB", 3000 to "Dev Server (Node/React)",
        3306 to "MySQL / MariaDB", 3389 to "RDP", 5000 to "Flask / Dev API", 5432 to "PostgreSQL",
        5672 to "RabbitMQ", 6379 to "Redis", 8000 to "HTTP Alt / Django", 8080 to "HTTP Proxy / Alt",
        8443 to "HTTPS Alt", 9000 to "SonarQube / MinIO", 9090 to "Prometheus", 9200 to "Elasticsearch",
        27017 to "MongoDB"
    )

    val curatedEmojis = listOf(
        "🚀" to "rocket launch deploy", "🔥" to "fire hot lit", "✨" to "sparkles magic shine",
        "💻" to "laptop code dev", "🔐" to "locked key security", "🛡️" to "shield protect",
        "⚡" to "lightning fast power", "🎯" to "target bullseye goal", "🧩" to "puzzle module",
        "🛠️" to "tools wrench build", "📦" to "package box docker", "🌐" to "globe web network",
        "📡" to "satellite antenna signal", "🐛" to "bug insect debug", "🧪" to "test tube experiment",
        "📊" to "chart bar stats", "⏱️" to "stopwatch timer", "📁" to "folder directory",
        "📝" to "memo note edit", "🔍" to "search magnify", "⚠️" to "warning alert",
        "✅" to "check mark done ok", "❌" to "cross error fail", "💡" to "lightbulb idea tip",
        "🎉" to "party tada celebrate", "❤️" to "heart love favorite", "⭐" to "star bookmark",
        "🤖" to "robot bot auto", "🔑" to "key password crypto", "🧠" to "brain smart",
        "☕" to "coffee java break", "🌙" to "moon dark night", "☀️" to "sun light mode",
        "🔗" to "link url chain", "📋" to "clipboard copy", "🗂️" to "card index database",
        "🧭" to "compass navigate", "📐" to "ruler triangle math", "💎" to "gem diamond premium",
        "🎨" to "palette color art"
    )

    // === Genuine Offline QR Code Bitmap Generator via ZXing ===
    fun generateQrBitmap(
        content: String,
        sizePx: Int = 512,
        fgColor: Int = AndroidColor.BLACK,
        bgColor: Int = AndroidColor.WHITE,
        ecc: ErrorCorrectionLevel = ErrorCorrectionLevel.M,
    ): Result<Bitmap> = runCatching {
        require(content.isNotBlank()) { "Enter text or URL to encode" }
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ecc,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val offset = y * w
            for (x in 0 until w) {
                pixels[offset + x] = if (matrix[x, y]) fgColor else bgColor
            }
        }
        Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun generateSvgPlaceholder(w: Int, h: Int, bg: String, fg: String, text: String, fontSize: Int): String {
        val label = text.ifBlank { "${w}x${h}" }
        return """
            <svg xmlns="http://www.w3.org/2000/svg" width="$w" height="$h" viewBox="0 0 $w $h">
              <rect width="100%" height="100%" fill="$bg" />
              <text x="50%" y="50%" fill="$fg" font-family="sans-serif" font-size="$fontSize" font-weight="600" text-anchor="middle" dominant-baseline="central">$label</text>
            </svg>
        """.trimIndent()
    }
}
