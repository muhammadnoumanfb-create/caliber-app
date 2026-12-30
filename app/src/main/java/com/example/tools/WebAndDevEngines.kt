package com.example.tools

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

object WebAndDevEngines {

    fun encodeUrl(input: String, component: Boolean): String {
        val enc = URLEncoder.encode(input, "UTF-8")
        return if (component) enc.replace("+", "%20")
        else enc.replace("+", "%20")
            .replace("%3A", ":").replace("%2F", "/").replace("%3F", "?")
            .replace("%3D", "=").replace("%26", "&").replace("%23", "#")
    }

    fun decodeUrl(input: String): Result<String> = runCatching {
        URLDecoder.decode(input, "UTF-8")
    }

    fun escapeHtml(input: String): String = buildString(input.length) {
        input.forEach { c ->
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }

    fun unescapeHtml(input: String): String = input
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .replace("&copy;", "©")
        .replace("&reg;", "®")
        .replace("&amp;", "&")
        .replace(Regex("&#x([0-9a-fA-F]+);")) { match ->
            val cp = match.groupValues[1].toIntOrNull(16)
            if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else match.value
        }
        .replace(Regex("&#(\\d+);")) { match ->
            val cp = match.groupValues[1].toIntOrNull()
            if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else match.value
        }

    data class ParsedUrl(
        val scheme: String,
        val userInfo: String,
        val host: String,
        val port: String,
        val path: String,
        val fragment: String,
        val queryParams: List<Pair<String, String>>,
    )

    fun parseUrl(raw: String): Result<ParsedUrl> = runCatching {
        val uri = URI(raw.trim())
        val params = uri.rawQuery?.split("&")?.filter { it.isNotEmpty() }?.map { pair ->
            val eq = pair.indexOf('=')
            if (eq >= 0) {
                URLDecoder.decode(pair.substring(0, eq), "UTF-8") to
                    URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
            } else {
                URLDecoder.decode(pair, "UTF-8") to ""
            }
        }.orEmpty()
        ParsedUrl(
            scheme = uri.scheme.orEmpty(),
            userInfo = uri.userInfo.orEmpty(),
            host = uri.host.orEmpty(),
            port = if (uri.port >= 0) uri.port.toString() else "default",
            path = uri.path.orEmpty().ifEmpty { "/" },
            fragment = uri.fragment.orEmpty(),
            queryParams = params
        )
    }

    data class JwtDetails(
        val headerPretty: String,
        val payloadPretty: String,
        val algorithm: String,
        val issuedAt: String?,
        val expiresAt: String?,
        val isExpired: Boolean?,
        val signatureValid: Boolean?,
    )

    fun parseJwt(token: String, secretForHs256: String): Result<JwtDetails> = runCatching {
        val parts = token.trim().removePrefix("Bearer ").trim().split(".")
        require(parts.size == 3) { "JWT must have 3 dot-separated parts (header.payload.signature)" }
        val hStr = String(Base64.decode(parts[0], Base64.URL_SAFE or Base64.NO_PADDING), Charsets.UTF_8)
        val pStr = String(Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING), Charsets.UTF_8)
        val hObj = JSONObject(hStr)
        val pObj = JSONObject(pStr)
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.getDefault())
        val iat = if (pObj.has("iat")) sdf.format(Date(pObj.getLong("iat") * 1000L)) else null
        val expMs = if (pObj.has("exp")) pObj.getLong("exp") * 1000L else null
        val exp = expMs?.let { sdf.format(Date(it)) }
        val isExp = expMs?.let { System.currentTimeMillis() > it }
        val alg = hObj.optString("alg", "none")
        val sigValid: Boolean? = if (secretForHs256.isNotEmpty() && alg == "HS256") {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(secretForHs256.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            val signed = mac.doFinal("${parts[0]}.${parts[1]}".toByteArray(Charsets.UTF_8))
            val expectedSig = Base64.encodeToString(signed, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
            expectedSig == parts[2]
        } else null
        JwtDetails(hObj.toString(2), pObj.toString(2), alg, iat, exp, isExp, sigValid)
    }

    // RFC 6238 TOTP offline generator
    fun decodeBase32(input: String): Result<ByteArray> = runCatching {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val clean = input.uppercase().replace(Regex("[^A-Z2-7]"), "")
        require(clean.isNotEmpty()) { "Enter a Base32 secret (e.g. JBSWY3DPEHPK3PXP)" }
        var bits = 0
        var value = 0
        val out = mutableListOf<Byte>()
        for (c in clean) {
            val idx = alphabet.indexOf(c)
            if (idx < 0) continue
            value = (value shl 5) or idx
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.add(((value ushr bits) and 0xFF).toByte())
            }
        }
        out.toByteArray()
    }

    fun generateTotp(
        base32Secret: String,
        periodSeconds: Int = 30,
        digits: Int = 6,
        algorithm: String = "HmacSHA1",
        nowSeconds: Long = System.currentTimeMillis() / 1000L,
    ): Result<Pair<String, Int>> = runCatching {
        val key = decodeBase32(base32Secret).getOrThrow()
        val counter = nowSeconds / periodSeconds
        val remaining = (periodSeconds - (nowSeconds % periodSeconds)).toInt()
        val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()
        val mac = Mac.getInstance(algorithm)
        mac.init(SecretKeySpec(key, algorithm))
        val hash = mac.doFinal(counterBytes)
        val offset = hash[hash.size - 1].toInt() and 0x0F
        val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)
        val mod = 10.0.pow(digits).toInt()
        val otp = (binary % mod).toString().padStart(digits, '0')
        otp to remaining
    }

    data class HttpStatusInfo(val code: Int, val title: String, val desc: String)

    val httpStatuses = listOf(
        HttpStatusInfo(100, "Continue", "Server received headers; client should proceed."),
        HttpStatusInfo(101, "Switching Protocols", "Protocol switch requested (e.g., WebSocket)."),
        HttpStatusInfo(200, "OK", "Request succeeded."),
        HttpStatusInfo(201, "Created", "New resource created successfully."),
        HttpStatusInfo(202, "Accepted", "Accepted for asynchronous processing."),
        HttpStatusInfo(204, "No Content", "Succeeded with no response body."),
        HttpStatusInfo(206, "Partial Content", "Partial range response (streaming/resume)."),
        HttpStatusInfo(301, "Moved Permanently", "Permanent redirect to new URI."),
        HttpStatusInfo(302, "Found", "Temporary redirect."),
        HttpStatusInfo(304, "Not Modified", "Cached version is still valid."),
        HttpStatusInfo(307, "Temporary Redirect", "Temporary redirect preserving HTTP method."),
        HttpStatusInfo(308, "Permanent Redirect", "Permanent redirect preserving HTTP method."),
        HttpStatusInfo(400, "Bad Request", "Malformed syntax or invalid parameters."),
        HttpStatusInfo(401, "Unauthorized", "Authentication required or failed."),
        HttpStatusInfo(403, "Forbidden", "Authenticated, but lacking permission."),
        HttpStatusInfo(404, "Not Found", "Requested resource does not exist."),
        HttpStatusInfo(405, "Method Not Allowed", "HTTP verb not supported for endpoint."),
        HttpStatusInfo(408, "Request Timeout", "Server timed out waiting for request."),
        HttpStatusInfo(409, "Conflict", "Request conflicts with current resource state."),
        HttpStatusInfo(410, "Gone", "Resource permanently removed."),
        HttpStatusInfo(413, "Payload Too Large", "Request body exceeds server limit."),
        HttpStatusInfo(415, "Unsupported Media Type", "Content-Type not supported."),
        HttpStatusInfo(418, "I'm a teapot", "RFC 2324 playful teapot status."),
        HttpStatusInfo(422, "Unprocessable Entity", "Valid syntax, semantic validation error."),
        HttpStatusInfo(429, "Too Many Requests", "Rate limit exceeded."),
        HttpStatusInfo(500, "Internal Server Error", "Unexpected server-side exception."),
        HttpStatusInfo(501, "Not Implemented", "Server lacks required functionality."),
        HttpStatusInfo(502, "Bad Gateway", "Invalid upstream server response."),
        HttpStatusInfo(503, "Service Unavailable", "Temporarily overloaded or under maintenance."),
        HttpStatusInfo(504, "Gateway Timeout", "Upstream server timed out."),
    )

    val mimeTypes = listOf(
        "json" to "application/json",
        "xml" to "application/xml",
        "html" to "text/html",
        "css" to "text/css",
        "js" to "application/javascript",
        "ts" to "application/typescript",
        "txt" to "text/plain",
        "csv" to "text/csv",
        "md" to "text/markdown",
        "yaml" to "application/yaml",
        "pdf" to "application/pdf",
        "zip" to "application/zip",
        "gz" to "application/gzip",
        "tar" to "application/x-tar",
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "svg" to "image/svg+xml",
        "ico" to "image/x-icon",
        "avif" to "image/avif",
        "mp3" to "audio/mpeg",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "mp4" to "video/mp4",
        "webm" to "video/webm",
        "woff2" to "font/woff2",
        "ttf" to "font/ttf",
        "wasm" to "application/wasm",
        "apk" to "application/vnd.android.package-archive",
        "sql" to "application/sql",
    )

    fun parseUserAgent(ua: String): Map<String, String> {
        val s = ua.trim()
        val browser = when {
            s.contains("Edg/") -> "Edge " + Regex("Edg/([\\d.]+)").find(s)?.groupValues?.get(1).orEmpty()
            s.contains("OPR/") -> "Opera " + Regex("OPR/([\\d.]+)").find(s)?.groupValues?.get(1).orEmpty()
            s.contains("Chrome/") -> "Chrome " + Regex("Chrome/([\\d.]+)").find(s)?.groupValues?.get(1).orEmpty()
            s.contains("Firefox/") -> "Firefox " + Regex("Firefox/([\\d.]+)").find(s)?.groupValues?.get(1).orEmpty()
            s.contains("Version/") && s.contains("Safari/") -> "Safari " + Regex("Version/([\\d.]+)").find(s)?.groupValues?.get(1).orEmpty()
            s.contains("curl/") -> "cURL " + Regex("curl/([\\d.]+)").find(s)?.groupValues?.get(1).orEmpty()
            else -> "Unknown"
        }
        val os = when {
            s.contains("Android") -> Regex("Android ([\\d.]+)").find(s)?.value ?: "Android"
            s.contains("iPhone OS") || s.contains("CPU OS") -> "iOS " + (Regex("OS ([\\d_]+)").find(s)?.groupValues?.get(1)?.replace('_', '.') ?: "")
            s.contains("Windows NT 10.0") -> "Windows 10 / 11"
            s.contains("Mac OS X") -> "macOS " + (Regex("Mac OS X ([\\d_]+)").find(s)?.groupValues?.get(1)?.replace('_', '.') ?: "")
            s.contains("Linux") -> "Linux"
            else -> "Unknown"
        }
        val engine = when {
            s.contains("AppleWebKit") && s.contains("Chrome") -> "Blink"
            s.contains("AppleWebKit") -> "WebKit"
            s.contains("Gecko/") -> "Gecko"
            else -> "Unknown"
        }
        val device = when {
            s.contains("Mobile") || s.contains("iPhone") -> "Mobile"
            s.contains("Tablet") || s.contains("iPad") -> "Tablet"
            s.contains("Bot", true) || s.contains("Spider", true) || s.contains("curl") -> "Bot / CLI"
            else -> "Desktop"
        }
        return linkedMapOf("Browser" to browser.trim(), "Operating System" to os.trim(), "Engine" to engine, "Device Type" to device)
    }

    // JSON formatting & sorting
    fun formatJson(input: String, indentSpaces: Int, sortKeys: Boolean): Result<String> = runCatching {
        val t = input.trim()
        require(t.isNotEmpty()) { "Enter JSON content" }
        val node: Any = if (t.startsWith("[")) JSONArray(t) else JSONObject(t)
        val normalized = if (sortKeys) sortJsonNode(node) else node
        when (normalized) {
            is JSONObject -> if (indentSpaces <= 0) normalized.toString() else normalized.toString(indentSpaces)
            is JSONArray -> if (indentSpaces <= 0) normalized.toString() else normalized.toString(indentSpaces)
            else -> normalized.toString()
        }
    }

    private fun sortJsonNode(node: Any?): Any? = when (node) {
        is JSONObject -> {
            val out = JSONObject()
            node.keys().asSequence().sorted().forEach { k -> out.put(k, sortJsonNode(node.get(k))) }
            out
        }
        is JSONArray -> {
            val out = JSONArray()
            for (i in 0 until node.length()) out.put(sortJsonNode(node.get(i)))
            out
        }
        else -> node
    }

    fun diffJson(leftStr: String, rightStr: String): Result<List<String>> = runCatching {
        val l = JSONObject(leftStr.trim())
        val r = JSONObject(rightStr.trim())
        val changes = mutableListOf<String>()
        fun walk(path: String, a: Any?, b: Any?) {
            if (a is JSONObject && b is JSONObject) {
                val allKeys = (a.keys().asSequence() + b.keys().asSequence()).toSet().sorted()
                for (k in allKeys) {
                    val p = if (path.isEmpty()) k else "$path.$k"
                    when {
                        !a.has(k) -> changes.add("+ $p = ${b.get(k)}")
                        !b.has(k) -> changes.add("- $p = ${a.get(k)}")
                        else -> walk(p, a.get(k), b.get(k))
                    }
                }
            } else if (a?.toString() != b?.toString()) {
                changes.add("~ $path: $a  →  $b")
            }
        }
        walk("", l, r)
        changes
    }

    // SQL Formatter
    private val sqlKeywords = listOf(
        "SELECT", "FROM", "WHERE", "INNER JOIN", "LEFT JOIN", "RIGHT JOIN", "FULL JOIN", "JOIN",
        "ON", "GROUP BY", "ORDER BY", "HAVING", "LIMIT", "OFFSET", "INSERT INTO", "VALUES",
        "UPDATE", "SET", "DELETE FROM", "CREATE TABLE", "ALTER TABLE", "DROP TABLE", "AND", "OR", "UNION ALL", "UNION"
    )

    fun formatSql(sql: String, minify: Boolean): String {
        val collapsed = sql.trim().replace(Regex("\\s+"), " ")
        if (minify) return collapsed
        var out = collapsed
        val sortedKw = sqlKeywords.sortedByDescending { it.length }
        sortedKw.forEach { kw ->
            val regex = Regex("(?i)\\b${Regex.escape(kw)}\\b")
            out = regex.replace(out) { m ->
                val upper = m.value.uppercase()
                if (upper in listOf("AND", "OR", "ON")) "\n  $upper"
                else "\n$upper"
            }
        }
        return out.replace(",", ",\n  ").trimStart()
    }

    // XML Formatter
    fun formatXml(xml: String, minify: Boolean): String {
        val cleaned = xml.trim().replace(Regex(">\\s+<"), "><")
        if (minify) return cleaned
        val tokens = Regex("(<[^>]+>|[^<]+)").findAll(cleaned).map { it.value }.toList()
        var indent = 0
        return buildString {
            tokens.forEach { tok ->
                val t = tok.trim()
                if (t.isEmpty()) return@forEach
                when {
                    t.startsWith("</") -> {
                        indent = (indent - 1).coerceAtLeast(0)
                        append("  ".repeat(indent)).append(t).append("\n")
                    }
                    t.startsWith("<?") || t.startsWith("<!") || t.endsWith("/>") -> {
                        append("  ".repeat(indent)).append(t).append("\n")
                    }
                    t.startsWith("<") -> {
                        append("  ".repeat(indent)).append(t).append("\n")
                        indent++
                    }
                    else -> {
                        append("  ".repeat(indent)).append(t).append("\n")
                    }
                }
            }
        }.trimEnd()
    }

    // Crontab parser & next execution calculator
    fun describeCron(expr: String): Result<Pair<String, List<String>>> = runCatching {
        val fields = expr.trim().split(Regex("\\s+"))
        require(fields.size == 5) { "Cron expression requires 5 fields: min hour day month weekday" }
        val (minF, hrF, domF, monF, dowF) = fields
        val mins = expandCronField(minF, 0, 59)
        val hrs = expandCronField(hrF, 0, 23)
        val doms = expandCronField(domF, 1, 31)
        val mons = expandCronField(monF, 1, 12)
        val dows = expandCronField(dowF, 0, 6)

        val desc = buildString {
            append(
                when {
                    minF == "*" && hrF == "*" -> "Every minute"
                    minF.startsWith("*/") && hrF == "*" -> "Every ${minF.removePrefix("*/")} minutes"
                    hrF.startsWith("*/") -> "At minute $minF past every ${hrF.removePrefix("*/")} hours"
                    else -> "At ${hrF.padStart(2, '0')}:${minF.padStart(2, '0')}"
                }
            )
            if (domF != "*") append(", on day $domF of the month")
            if (monF != "*") append(", in month $monF")
            if (dowF != "*") {
                val names = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
                val label = dows.mapNotNull { names.getOrNull(it) }.joinToString(", ")
                append(", on $label")
            }
        }

        val cal = Calendar.getInstance().apply {
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, 1)
        }
        val sdf = SimpleDateFormat("EEE, MMM dd yyyy · HH:mm", Locale.getDefault())
        val nextRuns = mutableListOf<String>()
        var safety = 0
        while (nextRuns.size < 5 && safety < 525600) {
            val m = cal.get(Calendar.MINUTE)
            val h = cal.get(Calendar.HOUR_OF_DAY)
            val dom = cal.get(Calendar.DAY_OF_MONTH)
            val mon = cal.get(Calendar.MONTH) + 1
            val dow = cal.get(Calendar.DAY_OF_WEEK) - 1
            if (m in mins && h in hrs && dom in doms && mon in mons && dow in dows) {
                nextRuns.add(sdf.format(cal.time))
            }
            cal.add(Calendar.MINUTE, 1)
            safety++
        }
        desc to nextRuns
    }

    private fun expandCronField(field: String, min: Int, max: Int): Set<Int> {
        val result = sortedSetOf<Int>()
        field.split(",").forEach { part ->
            val stepSplit = part.split("/")
            val step = if (stepSplit.size == 2) stepSplit[1].toInt().coerceAtLeast(1) else 1
            val rangePart = stepSplit[0]
            when {
                rangePart == "*" -> for (i in min..max step step) result.add(i)
                rangePart.contains("-") -> {
                    val bounds = rangePart.split("-")
                    require(bounds.size == 2) { "Invalid cron range: $rangePart" }
                    val a = bounds[0].toInt()
                    val b = bounds[1].toInt()
                    require(a <= b) { "Invalid cron range order: $rangePart" }
                    for (i in a.coerceIn(min, max)..b.coerceIn(min, max) step step) result.add(i)
                }
                else -> {
                    val v = rangePart.toInt()
                    require(v in min..max) { "Value $v out of range ($min..$max)" }
                    result.add(v)
                }
            }
        }
        return result
    }

    // Docker Run -> docker-compose.yml
    fun dockerRunToCompose(cmd: String): String {
        val normalized = cmd.replace("\\\n", " ").replace(Regex("\\s+"), " ").trim()
        val tokens = mutableListOf<String>()
        val matcher = Regex("\"([^\"]*)\"|'([^']*)'|(\\S+)").findAll(normalized)
        matcher.forEach { m -> tokens.add(m.groupValues[1].ifEmpty { m.groupValues[2].ifEmpty { m.groupValues[3] } }) }
        var i = 0
        if (tokens.firstOrNull() == "docker") i++
        if (tokens.getOrNull(i) == "run") i++
        var name = "app"
        var restart = ""
        var network = ""
        val ports = mutableListOf<String>()
        val vols = mutableListOf<String>()
        val envs = mutableListOf<String>()
        var image = ""
        val cmdArgs = mutableListOf<String>()
        while (i < tokens.size) {
            val t = tokens[i]
            when {
                image.isNotEmpty() -> cmdArgs.add(t)
                t == "-p" || t == "--publish" -> { tokens.getOrNull(++i)?.let { ports.add(it) } }
                t == "-v" || t == "--volume" -> { tokens.getOrNull(++i)?.let { vols.add(it) } }
                t == "-e" || t == "--env" -> { tokens.getOrNull(++i)?.let { envs.add(it) } }
                t == "--name" -> { tokens.getOrNull(++i)?.let { name = it } }
                t == "--restart" -> { tokens.getOrNull(++i)?.let { restart = it } }
                t == "--network" || t == "--net" -> { tokens.getOrNull(++i)?.let { network = it } }
                t.startsWith("-") -> { if (t in listOf("--hostname", "-h", "-u", "--user", "-w", "--workdir", "--entrypoint")) i++ }
                else -> image = t
            }
            i++
        }
        return buildString {
            appendLine("services:")
            appendLine("  $name:")
            appendLine("    image: ${image.ifEmpty { "nginx:latest" }}")
            appendLine("    container_name: $name")
            if (restart.isNotEmpty()) appendLine("    restart: $restart")
            if (ports.isNotEmpty()) {
                appendLine("    ports:")
                ports.forEach { appendLine("      - \"$it\"") }
            }
            if (vols.isNotEmpty()) {
                appendLine("    volumes:")
                vols.forEach { appendLine("      - $it") }
            }
            if (envs.isNotEmpty()) {
                appendLine("    environment:")
                envs.forEach { appendLine("      - $it") }
            }
            if (network.isNotEmpty()) {
                appendLine("    networks:")
                appendLine("      - $network")
            }
            if (cmdArgs.isNotEmpty()) {
                appendLine("    command: ${cmdArgs.joinToString(" ")}")
            }
            if (network.isNotEmpty()) {
                appendLine("\nnetworks:")
                appendLine("  $network:")
                appendLine("    external: true")
            }
        }.trimEnd()
    }

    fun normalizeEmail(email: String): String {
        val parts = email.trim().lowercase().split("@")
        if (parts.size != 2) return email.trim()
        var (local, domain) = parts
        if (domain == "googlemail.com") domain = "gmail.com"
        if (domain == "gmail.com") {
            local = local.substringBefore("+").replace(".", "")
        } else if (domain in listOf("outlook.com", "hotmail.com", "live.com", "icloud.com", "protonmail.com", "proton.me")) {
            local = local.substringBefore("+")
        }
        return "$local@$domain"
    }

    data class GitCommand(val group: String, val desc: String, val cmd: String)

    val gitCheatsheet = listOf(
        GitCommand("Setup", "Initialize new repository", "git init"),
        GitCommand("Setup", "Clone repository", "git clone <url>"),
        GitCommand("Stage & Commit", "Stage all changes", "git add -A"),
        GitCommand("Stage & Commit", "Commit with message", "git commit -m \"feat: message\""),
        GitCommand("Stage & Commit", "Amend last commit", "git commit --amend --no-edit"),
        GitCommand("Branching", "Create & switch branch", "git switch -c <branch>"),
        GitCommand("Branching", "List all branches", "git branch -a"),
        GitCommand("Branching", "Delete merged branch", "git branch -d <branch>"),
        GitCommand("Branching", "Interactive rebase", "git rebase -i HEAD~3"),
        GitCommand("Sync", "Pull with rebase", "git pull --rebase"),
        GitCommand("Sync", "Push & set upstream", "git push -u origin <branch>"),
        GitCommand("Sync", "Fetch & prune remotes", "git fetch --prune"),
        GitCommand("Stash", "Stash uncommitted changes", "git stash push -m \"wip\""),
        GitCommand("Stash", "Apply & remove stash", "git stash pop"),
        GitCommand("Undo", "Unstage file", "git restore --staged <file>"),
        GitCommand("Undo", "Soft undo last commit", "git reset --soft HEAD~1"),
        GitCommand("Undo", "Revert commit safely", "git revert <commit>"),
        GitCommand("Inspect", "Compact graph log", "git log --oneline --graph --decorate"),
        GitCommand("Inspect", "Show staged diff", "git diff --staged"),
        GitCommand("Inspect", "Blame line author", "git blame <file>"),
    )
}
