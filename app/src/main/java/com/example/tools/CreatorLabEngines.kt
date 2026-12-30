package com.example.tools

import kotlin.random.Random

object CreatorLabEngines {

    // === 1. SYNTHETIC TEST ADDRESS GENERATOR (12 Countries, placeholder formats only) ===
    data class GeneratedAddress(
        val country: String,
        val countryCode: String,
        val fullName: String,
        val street: String,
        val city: String,
        val stateRegion: String,
        val postalCode: String,
        val phone: String,
        val formattedBlock: String,
    )

    private data class CountryData(
        val name: String,
        val code: String,
        val firstNames: List<String>,
        val lastNames: List<String>,
        val streets: List<String>,
        val cities: List<Pair<String, String>>, // city to state/region
        val zipGen: (Random) -> String,
        val phoneGen: (Random) -> String,
    )

    private fun digits(r: Random, n: Int): String = (1..n).map { r.nextInt(0, 10) }.joinToString("")
    private fun letters(r: Random, n: Int): String = (1..n).map { ('A' + r.nextInt(0, 26)) }.joinToString("")

    private val countries = listOf(
        CountryData(
            "United States", "US",
            listOf("Jordan", "Taylor", "Morgan", "Alex", "Casey", "Riley"),
            listOf("Miller", "Carter", "Hayes", "Brooks", "Parker", "Reed"),
            listOf("Maple Ave", "Oak St", "Cedar Blvd", "Pinecrest Rd", "Elmwood Dr", "Sunset Way"),
            listOf("Austin" to "TX", "Seattle" to "WA", "Denver" to "CO", "Boston" to "MA", "Chicago" to "IL", "Portland" to "OR"),
            { r -> "${r.nextInt(10001, 99950)}" },
            { r -> "+1 (555) 01${r.nextInt(10, 99)}-${digits(r, 4)}" }
        ),
        CountryData(
            "United Kingdom", "GB",
            listOf("Oliver", "Amelia", "Harry", "Isla", "Noah", "Freya"),
            listOf("Bennett", "Hughes", "Clark", "Wright", "Turner", "Ward"),
            listOf("Highfield Road", "Meadow Lane", "Station Road", "Queens Way", "Victoria Street", "Park View"),
            listOf("Manchester" to "Greater Manchester", "Bristol" to "Avon", "Leeds" to "West Yorkshire", "Edinburgh" to "Scotland", "London" to "Greater London"),
            { r -> "${letters(r, 2)}${r.nextInt(1, 20)} ${r.nextInt(1, 9)}${letters(r, 2)}" },
            { r -> "+44 7700 900${digits(r, 3)}" }
        ),
        CountryData(
            "Canada", "CA",
            listOf("Liam", "Chloe", "Ethan", "Maya", "Lucas", "Nora"),
            listOf("Martin", "Campbell", "Roy", "Wilson", "Gagnon", "Bouchard"),
            listOf("King St W", "Bayview Ave", "Wellington Rd", "Main St", "Spruce Dr", "Lakeshore Blvd"),
            listOf("Toronto" to "ON", "Vancouver" to "BC", "Calgary" to "AB", "Montreal" to "QC", "Ottawa" to "ON"),
            { r -> "${letters(r, 1)}${r.nextInt(1, 9)}${letters(r, 1)} ${r.nextInt(1, 9)}${letters(r, 1)}${r.nextInt(1, 9)}" },
            { r -> "+1 (416) 555-01${digits(r, 2)}" }
        ),
        CountryData(
            "Pakistan", "PK",
            listOf("Hamza", "Ayesha", "Bilal", "Zainab", "Usman", "Hina"),
            listOf("Ahmed", "Khan", "Malik", "Raza", "Sheikh", "Siddiqui"),
            listOf("Jinnah Boulevard", "Canal Bank Road", "Margalla Avenue", "Clifton Block Rd", "University Rd", "Model Town Link"),
            listOf("Lahore" to "Punjab", "Karachi" to "Sindh", "Islamabad" to "ICT", "Rawalpindi" to "Punjab", "Faisalabad" to "Punjab"),
            { r -> "${r.nextInt(10000, 79999)}" },
            { r -> "+92 300 000${digits(r, 4)}" }
        ),
        CountryData(
            "India", "IN",
            listOf("Aarav", "Ananya", "Rohan", "Diya", "Kabir", "Meera"),
            listOf("Sharma", "Patel", "Verma", "Nair", "Mehta", "Kapoor"),
            listOf("MG Road", "Indiranagar 100ft Rd", "Ring Road", "Park Street", "Linking Road", "Civil Lines"),
            listOf("Bengaluru" to "KA", "Mumbai" to "MH", "New Delhi" to "DL", "Pune" to "MH", "Hyderabad" to "TS"),
            { r -> "${r.nextInt(110001, 699999)}" },
            { r -> "+91 98000 ${digits(r, 5)}" }
        ),
        CountryData(
            "Germany", "DE",
            listOf("Lukas", "Hannah", "Felix", "Mia", "Jonas", "Lena"),
            listOf("Weber", "Schmidt", "Wagner", "Becker", "Hoffmann", "Koch"),
            listOf("Hauptstrasse", "Bahnhofstrasse", "Lindenweg", "Gartenstrasse", "Schulstrasse", "Bergstrasse"),
            listOf("Berlin" to "Berlin", "Munich" to "Bavaria", "Hamburg" to "Hamburg", "Cologne" to "NRW", "Frankfurt" to "Hesse"),
            { r -> "${r.nextInt(10115, 97999)}" },
            { r -> "+49 30 555${digits(r, 5)}" }
        ),
        CountryData(
            "France", "FR",
            listOf("Leo", "Emma", "Gabriel", "Lea", "Arthur", "Chloe"),
            listOf("Bernard", "Dubois", "Moreau", "Laurent", "Lefevre", "Roux"),
            listOf("Rue de la Paix", "Avenue Victor Hugo", "Rue Pasteur", "Boulevard Voltaire", "Rue des Lilas"),
            listOf("Paris" to "Ile-de-France", "Lyon" to "Auvergne-Rhone-Alpes", "Marseille" to "PACA", "Toulouse" to "Occitanie"),
            { r -> "${r.nextInt(10000, 95999)}" },
            { r -> "+33 1 55 00 ${digits(r, 2)} ${digits(r, 2)}" }
        ),
        CountryData(
            "UAE", "AE",
            listOf("Omar", "Layla", "Zaid", "Noor", "Kareem", "Mariam"),
            listOf("Al-Mansoori", "Haddad", "Rahman", "Nasir", "Farooq", "Saleh"),
            listOf("Al Wasl Road", "Jumeirah Beach Rd", "Corniche Street", "Business Bay Blvd", "Al Rigga St"),
            listOf("Dubai" to "Dubai", "Abu Dhabi" to "Abu Dhabi", "Sharjah" to "Sharjah"),
            { r -> "PO Box ${r.nextInt(10000, 99999)}" },
            { r -> "+971 50 000 ${digits(r, 4)}" }
        ),
        CountryData(
            "Australia", "AU",
            listOf("Jack", "Charlotte", "Oliver", "Mia", "Henry", "Grace"),
            listOf("Taylor", "Walker", "Kelly", "Young", "King", "Scott"),
            listOf("George Street", "Collins Street", "Queen Street", "Beach Road", "Victoria Ave"),
            listOf("Sydney" to "NSW", "Melbourne" to "VIC", "Brisbane" to "QLD", "Perth" to "WA"),
            { r -> "${r.nextInt(2000, 6999)}" },
            { r -> "+61 491 570 ${digits(r, 3)}" }
        ),
        CountryData(
            "Japan", "JP",
            listOf("Haruto", "Yui", "Ren", "Aoi", "Sota", "Hina"),
            listOf("Sato", "Suzuki", "Takahashi", "Tanaka", "Watanabe", "Ito"),
            listOf("Sakura-dori", "Aoyama Ave", "Namba Walk", "Shijo St", "Chuo-dori"),
            listOf("Tokyo" to "Tokyo", "Osaka" to "Osaka", "Kyoto" to "Kyoto", "Fukuoka" to "Fukuoka"),
            { r -> "${r.nextInt(100, 999)}-${digits(r, 4)}" },
            { r -> "+81 3-5550-${digits(r, 4)}" }
        ),
        CountryData(
            "Brazil", "BR",
            listOf("Miguel", "Sofia", "Arthur", "Alice", "Heitor", "Julia"),
            listOf("Silva", "Santos", "Oliveira", "Souza", "Costa", "Pereira"),
            listOf("Av Paulista", "Rua das Flores", "Av Atlantica", "Rua XV de Novembro", "Av Brasil"),
            listOf("Sao Paulo" to "SP", "Rio de Janeiro" to "RJ", "Curitiba" to "PR", "Belo Horizonte" to "MG"),
            { r -> "${r.nextInt(10000, 89999)}-${digits(r, 3)}" },
            { r -> "+55 11 90000-${digits(r, 4)}" }
        ),
        CountryData(
            "Spain", "ES",
            listOf("Mateo", "Lucia", "Hugo", "Martina", "Martin", "Sofia"),
            listOf("Garcia", "Fernandez", "Lopez", "Martinez", "Sanchez", "Ruiz"),
            listOf("Calle Mayor", "Gran Via", "Paseo del Prado", "Calle del Sol", "Av Diagonal"),
            listOf("Madrid" to "Madrid", "Barcelona" to "Catalonia", "Valencia" to "Valencia", "Seville" to "Andalusia"),
            { r -> "${r.nextInt(10001, 52080)}" },
            { r -> "+34 910 00 ${digits(r, 2)} ${digits(r, 2)}" }
        ),
    )

    val countryNames: List<String> = countries.map { it.name }

    fun generateAddress(countryName: String, seed: Long = System.nanoTime()): GeneratedAddress {
        val rng = Random(seed)
        val c = countries.firstOrNull { it.name == countryName } ?: countries.first()
        val first = c.firstNames[rng.nextInt(c.firstNames.size)]
        val last = c.lastNames[rng.nextInt(c.lastNames.size)]
        val num = rng.nextInt(12, 980)
        val street = "$num ${c.streets[rng.nextInt(c.streets.size)]}"
        val (city, region) = c.cities[rng.nextInt(c.cities.size)]
        val zip = c.zipGen(rng)
        val phone = c.phoneGen(rng)
        val block = buildString {
            appendLine("$first $last")
            appendLine(street)
            appendLine("$city, $region $zip")
            appendLine(c.name)
            append("Phone: $phone")
        }
        return GeneratedAddress(c.name, c.code, "$first $last", street, city, region, zip, phone, block)
    }

    // === 2. SOCIAL MEDIA USERNAME GENERATOR ===
    val usernameVibes = listOf("Aesthetic", "Gaming", "Tech/Dev", "Minimal", "Pro/Brand", "Funny")

    private val vibeWords = mapOf(
        "Aesthetic" to Pair(
            listOf("soft", "velvet", "luna", "cloud", "glow", "dream", "aura", "ivory", "mist", "serene"),
            listOf("vibes", "diary", "studio", "bloom", "muse", "notes", "haven", "echo", "mode", "club")
        ),
        "Gaming" to Pair(
            listOf("shadow", "nova", "pixel", "apex", "hyper", "frost", "blaze", "ghost", "turbo", "neon"),
            listOf("plays", "fps", "gg", "x", "clutch", "zone", "ops", "quest", "strike", "tv")
        ),
        "Tech/Dev" to Pair(
            listOf("dev", "byte", "code", "stack", "sync", "build", "logic", "sudo", "null", "craft"),
            listOf("lab", "ops", "hq", "io", "works", "builds", "bit", "flow", "core", "hub")
        ),
        "Minimal" to Pair(
            listOf("its", "just", "by", "the", "im", "hey", "real", "pure", "only", "hi"),
            listOf("Co", "Daily", "Logs", "Files", "Edit", "Snap", "Cut", "Note", "Feed", "Space")
        ),
        "Pro/Brand" to Pair(
            listOf("official", "create", "studio", "prime", "peak", "bold", "north", "metro", "clear", "next"),
            listOf("media", "official", "studio", "hq", "group", "creative", "films", "edits", "daily", "co")
        ),
        "Funny" to Pair(
            listOf("sleepy", "crispy", "salty", "chaotic", "snack", "tiny", "chill", "wobbly", "hungry", "spicy"),
            listOf("potato", "panda", "noodle", "taco", "wizard", "goblin", "toast", "duck", "gremlin", "vibe")
        ),
    )

    fun generateUsernames(
        keyword: String,
        vibe: String,
        includeNumbers: Boolean,
        useSeparator: Boolean,
        seed: Long = System.nanoTime()
    ): List<String> {
        val rng = Random(seed)
        val clean = keyword.trim().lowercase().replace(Regex("[^a-z0-9]"), "").ifEmpty { "creator" }
        val (prefixes, suffixes) = vibeWords[vibe] ?: vibeWords.values.first()
        val sep = if (useSeparator) listOf("_", ".").random(rng) else ""
        val out = linkedSetOf<String>()

        while (out.size < 12) {
            val pre = prefixes[rng.nextInt(prefixes.size)]
            val suf = suffixes[rng.nextInt(suffixes.size)]
            val num = if (includeNumbers) "${rng.nextInt(10, 999)}" else ""
            val handle = when (out.size % 6) {
                0 -> "$pre$sep$clean$num"
                1 -> "$clean$sep$suf$num"
                2 -> "${clean}${suf.replaceFirstChar { it.lowercase() }}$num"
                3 -> "${pre}_${clean}"
                4 -> "$clean.$suf"
                else -> "${clean}${if (includeNumbers) rng.nextInt(1, 99) else "x"}$suf"
            }.take(24)
            out.add(handle)
        }
        return out.toList()
    }

    // === 3. VIDEO HOOK & SCRIPT BUILDER ===
    data class VideoScript(
        val format: String,
        val estDuration: String,
        val hooks: List<String>,
        val fullScript: String,
    )

    val scriptFormats = listOf("Short / Reel", "YouTube Long", "Tutorial", "Review", "Storytime")

    fun buildVideoScript(topic: String, format: String): VideoScript {
        val t = topic.trim().ifEmpty { "editing faster on your phone" }
        val hooks = listOf(
            "Stop doing $t the slow way — try this 30-second switch instead.",
            "I tested 5 methods for $t and only 1 actually worked.",
            "Nobody tells beginners this secret about $t..."
        )
        val (dur, body) = when (format) {
            "Short / Reel" -> "30–45 sec" to """
                [0:00 HOOK]
                "${hooks[0]}"

                [0:04 PAIN / CONTEXT]
                Most people waste time on complicated setups for $t.

                [0:10 VALUE (3 QUICK BEATS)]
                1. Start with the simplest baseline first.
                2. Cut the fluff — keep only what improves the result.
                3. Save your go-to preset so next time takes 10 seconds.

                [0:28 PAYOFF]
                Look at the before vs. after right here — huge difference!

                [0:35 CTA]
                Save this reel & comment "GUIDE" if you want Part 2.
            """.trimIndent()

            "Tutorial" -> "3–6 min" to """
                [INTRO · 0:00]
                "By the end of this video, you'll master $t step by step."

                [STEP 1 · SETUP]
                Show what tools or settings you need (keep on-screen labels big).

                [STEP 2 · CORE PROCESS]
                Walk through the exact workflow live — zoom in on every tap/click.

                [STEP 3 · COMMON MISTAKE]
                "Here's the #1 mistake people make with $t and how to fix it fast."

                [RESULT & CTA]
                Compare final output with the start. Ask viewers what tutorial to make next!
            """.trimIndent()

            "Review" -> "4–8 min" to """
                [HOOK · 0:00]
                "After real daily testing, is $t actually worth your time?"

                [FIRST IMPRESSIONS]
                What immediately stood out (good and surprising).

                [3 PROS]
                • Highlight real speed or quality win #1
                • Mention everyday reliability #2
                • Call out standout feature #3

                [2 HONEST CONS]
                • What annoyed me or needs improvement
                • Who should skip this

                [VERDICT & CTA]
                Give a crisp 1–10 score and ask: would you pick this or an alternative?
            """.trimIndent()

            "Storytime" -> "60–90 sec" to """
                [HOOK · 0:00]
                "Here's how $t completely backfired — and the lesson it taught me."

                [THE SETUP]
                Set the scene in 2 punchy sentences (time, place, goal).

                [THE TWIST]
                Drop the unexpected problem right as tension peaks!

                [THE TURNAROUND]
                Explain the simple move that saved the day.

                [TAKEAWAY & CTA]
                "Next time you try $t, remember this first. Ever happened to you?"
            """.trimIndent()

            else -> "8–12 min" to """
                [COLD OPEN · 0:00]
                "${hooks[1]}"

                [STAKES · 0:20]
                Explain why $t matters right now and preview the final result.

                [ACT 1 · THE BASELINE]
                Break down how most people approach $t.

                [ACT 2 · DEEP DIVE]
                Share 3 concrete experiments, tips, or case studies with visual B-roll.

                [PATTERN INTERRUPT · 5:00]
                Switch camera angle / add quick summary graphic to reset retention.

                [FINAL REVEAL & OUTRO]
                Deliver the biggest takeaway and point viewers directly to your next video.
            """.trimIndent()
        }
        return VideoScript(format, dur, hooks, body)
    }

    // === 4. CAPTION & HASHTAG PACKS ===
    val hashtagPacks: Map<String, List<String>> = linkedMapOf(
        "Tech" to listOf("#tech", "#android", "#apps", "#productivity", "#gadgets", "#coding", "#software", "#techtips"),
        "Creator" to listOf("#contentcreator", "#videoediting", "#reels", "#youtubeshorts", "#filmmaking", "#creatorlife", "#viral"),
        "Fitness" to listOf("#fitness", "#workout", "#gym", "#healthyhabits", "#fitlife", "#training", "#wellness"),
        "Food" to listOf("#foodie", "#recipe", "#homecooking", "#delicious", "#foodporn", "#snacktime", "#cooking"),
        "Travel" to listOf("#travel", "#explore", "#wanderlust", "#roadtrip", "#adventure", "#photography", "#nature"),
        "Motivation" to listOf("#mindset", "#consistency", "#dailyhabits", "#growth", "#focus", "#goals", "#success"),
        "Gaming" to listOf("#gaming", "#gamer", "#gameplay", "#clips", "#esports", "#pcgaming", "#mobilegaming"),
        "Comedy" to listOf("#funny", "#relatable", "#memes", "#comedy", "#pov", "#laugh", "#viralreels"),
    )

    fun formatCreatorCaption(raw: String, niche: String, tagCount: Int, addCta: Boolean): String {
        val cleaned = raw.trim()
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")
        val tags = hashtagPacks[niche].orEmpty().take(tagCount.coerceIn(0, 10)).joinToString(" ")
        return buildString {
            if (cleaned.isNotEmpty()) append(cleaned)
            if (addCta) {
                if (isNotEmpty()) append("\n\n")
                append("Save this for later & drop your thoughts below!")
            }
            if (tags.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append(tags)
            }
        }
    }

    // === 5. YOUTUBE CHAPTER VALIDATOR & FORMATTER ===
    data class ChapterReport(
        val formatted: String,
        val valid: Boolean,
        val issues: List<String>,
        val count: Int,
    )

    fun parseAndValidateChapters(raw: String): ChapterReport {
        val parsed = mutableListOf<Pair<Int, String>>()
        val timeRegex = Regex("""^\s*(\d{1,2}:)?(\d{1,2}):(\d{2})\s+(.+)$""")
        raw.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val m = timeRegex.matchEntire(trimmed) ?: return@forEach
            val h = m.groupValues[1].removeSuffix(":").toIntOrNull() ?: 0
            val min = m.groupValues[2].toIntOrNull() ?: 0
            val sec = m.groupValues[3].toIntOrNull() ?: 0
            val totalSec = h * 3600 + min * 60 + sec
            val title = m.groupValues[4].trim()
            parsed.add(totalSec to title)
        }
        val sorted = parsed.sortedBy { it.first }
        val issues = mutableListOf<String>()
        if (sorted.isEmpty()) {
            issues.add("Add lines like \"0:00 Intro\" and \"1:15 Main Tip\".")
        } else {
            if (sorted.first().first != 0) issues.add("First chapter must start at 0:00.")
            if (sorted.size < 3) issues.add("YouTube requires at least 3 chapters.")
            for (i in 1 until sorted.size) {
                val gap = sorted[i].first - sorted[i - 1].first
                if (gap < 10) issues.add("Gap before \"${sorted[i].second}\" is ${gap}s (needs ≥10s).")
            }
        }
        val formatted = sorted.joinToString("\n") { (sec, title) ->
            val h = sec / 3600
            val m = (sec % 3600) / 60
            val s = sec % 60
            val ts = if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
            "$ts $title"
        }
        return ChapterReport(formatted, issues.isEmpty(), issues, sorted.size)
    }
}
