package com.example.tools

import kotlin.math.ceil
import kotlin.random.Random

object EverydayFunEngines {

    // === 1. EMOJI & VIBE COMBO GENERATOR ===
    val emojiMoods: Map<String, List<String>> = linkedMapOf(
        "Happy" to listOf("😄", "✨", "🌟", "☀️", "😊", "🎉", "💛", "🥳", "🌈", "🙌", "😁", "💫"),
        "Hype" to listOf("🔥", "🚀", "⚡", "💯", "🏆", "👑", "💥", "🎯", "🤩", "💪", "📈", "🔊"),
        "Chill" to listOf("☕", "🎧", "🌿", "🛋️", "🌙", "☁️", "😌", "🍵", "🪴", "🕯️", "🌊", "📖"),
        "Work" to listOf("💻", "📝", "⏰", "📊", "🧠", "✅", "📌", "🗂️", "💡", "🛠️", "🎯", "📅"),
        "Love" to listOf("❤️", "💕", "🥰", "🌹", "💌", "🫶", "✨", "😘", "💖", "🧸", "🦋", "💗"),
        "Food" to listOf("🍕", "🍔", "🍟", "🌮", "🍜", "🍣", "🍩", "🍪", "🍓", "🥑", "☕", "🍦"),
        "Travel" to listOf("✈️", "🗺️", "🏔️", "🏖️", "📸", "🧳", "🚗", "🌅", "🏕️", "🧭", "🌴", "🌍"),
        "Gaming" to listOf("🎮", "🕹️", "👾", "⚔️", "🛡️", "🎲", "🏆", "💀", "🔥", "🎧", "⭐", "🚀"),
        "Party" to listOf("🎉", "🎊", "🪩", "🎈", "🎶", "💃", "🕺", "🥳", "🍾", "✨", "🎁", "🎆"),
    )

    val kaomojiList: List<Pair<String, String>> = listOf(
        "Yay" to "(•̀ᴗ•́)و",
        "Shrug" to "¯\\_(ツ)_/¯",
        "Fight" to "(ง •̀_•́)ง",
        "Hug" to "(づ｡◕‿‿◕｡)づ",
        "Happy" to "(*^▽^*)",
        "Sparkle" to "(✧ω✧)",
        "Cool" to "( •_•)>⌐■-■",
        "Flip" to "(╯°□°)╯︵ ┻━┻",
        "Fix" to "┬─┬ノ( º _ ºノ)",
        "Cute" to "(｡♥‿♥｡)",
        "Think" to "(・_・ヾ",
        "Wave" to "( ^_^)／",
    )

    fun generateEmojiCombo(mood: String, length: Int, seed: Long = System.nanoTime()): String {
        val pool = emojiMoods[mood] ?: emojiMoods.values.flatten()
        val rng = Random(seed)
        val count = length.coerceIn(2, 8)
        return List(count) { pool[rng.nextInt(pool.size)] }.joinToString(" ")
    }

    fun generateEmojiStory(seed: Long = System.nanoTime()): Pair<String, String> {
        val rng = Random(seed)
        val starters = listOf("🌅", "☕", "🚗", "✈️", "🌧️", "🎧", "📚", "🎮", "📱", "🏕️")
        val actions = listOf("🏃", "💡", "🛠️", "🎸", "📸", "🍕", "🚴", "🧠", "🎨", "🐕")
        val twists = listOf("⚡", "😂", "😱", "🔥", "🌈", "🎁", "🦄", "💥", "🌧️", "🤯")
        val endings = listOf("🏆", "😴", "🥳", "❤️", "🎉", "🌙", "💯", "✨", "😄", "🌟")
        val seq = listOf(
            starters[rng.nextInt(starters.size)],
            actions[rng.nextInt(actions.size)],
            twists[rng.nextInt(twists.size)],
            endings[rng.nextInt(endings.size)],
        ).joinToString(" → ")
        val prompts = listOf(
            "Explain this mini story in one sentence!",
            "Turn these 4 emojis into a 10-second reel idea.",
            "Send this to a friend and make them guess your day.",
            "Use this as a playful bio or caption hook."
        )
        return seq to prompts[rng.nextInt(prompts.size)]
    }

    // === 2. DAILY & FUN CHALLENGE GENERATOR ===
    data class ChallengeItem(
        val title: String,
        val description: String,
        val category: String,
        val difficulty: String,
        val duration: String,
    )

    val allChallenges: List<ChallengeItem> = listOf(
        // Fitness
        ChallengeItem("20-Rep Reset", "Do 20 squats or wall pushups right now, then drink a glass of water.", "Fitness", "Easy", "2 min"),
        ChallengeItem("Stair Sprint", "Walk briskly up and down stairs for 3 minutes without checking your phone.", "Fitness", "Medium", "3 min"),
        ChallengeItem("10-Minute Walk", "Step outside for a 10-minute walk with no headphones — notice 5 sounds.", "Fitness", "Easy", "10 min"),
        ChallengeItem("Plank Hold", "Hold a clean plank for 60 seconds (or 2×30s with a 10s rest).", "Fitness", "Spicy", "2 min"),
        // Creative
        ChallengeItem("One-Color Photo", "Take 3 photos of things around you that share the exact same color.", "Creative", "Easy", "5 min"),
        ChallengeItem("30-Second Sketch", "Grab any pen and sketch the object closest to your left hand without lifting it.", "Creative", "Easy", "1 min"),
        ChallengeItem("6-Word Story", "Write a complete mini story in exactly six words right now.", "Creative", "Medium", "3 min"),
        ChallengeItem("Hook Remix", "Rewrite your favorite movie plot as a viral 1-line YouTube title.", "Creative", "Spicy", "4 min"),
        // Focus
        ChallengeItem("Inbox Zero Burst", "Archive, reply to, or delete 10 old emails or unread notifications.", "Focus", "Easy", "5 min"),
        ChallengeItem("25m Deep Block", "Put your phone face-down and finish one single task for 25 minutes.", "Focus", "Medium", "25 min"),
        ChallengeItem("Desk Reset", "Clear every unnecessary item from your desk or workspace surface.", "Focus", "Easy", "4 min"),
        ChallengeItem("App Audit", "Uninstall or mute 2 apps that steal your attention every day.", "Focus", "Spicy", "3 min"),
        // Social
        ChallengeItem("Random Compliment", "Text one genuine, specific compliment to a friend or family member.", "Social", "Easy", "1 min"),
        ChallengeItem("Voice Note Check-In", "Send a 20-second voice note to someone you haven't talked to in weeks.", "Social", "Medium", "2 min"),
        ChallengeItem("Share a Win", "Ask a friend what their smallest win was this week and hype them up.", "Social", "Easy", "3 min"),
        ChallengeItem("Tech-Free Meal", "Eat your next meal completely screen-free and savor every bite.", "Social", "Spicy", "20 min"),
        // Mini-Quest
        ChallengeItem("Water First", "Fill a bottle and finish 500 ml of water before your next coffee or scroll.", "Mini-Quest", "Easy", "1 min"),
        ChallengeItem("3 Gratitudes", "Name 3 specific tiny things that made today slightly better.", "Mini-Quest", "Easy", "2 min"),
        ChallengeItem("Learn 1 Fact", "Read about one random historical event or word you've never heard of.", "Mini-Quest", "Medium", "5 min"),
        ChallengeItem("Future Note", "Save a 2-sentence encouraging note for yourself inside Caliber Vault.", "Mini-Quest", "Easy", "2 min"),
    )

    fun pickChallenge(category: String, difficulty: String, excludeTitle: String? = null): ChallengeItem {
        val filtered = allChallenges.filter { c ->
            (category == "All" || c.category == category) &&
                (difficulty == "All" || c.difficulty == difficulty)
        }.ifEmpty { allChallenges }
        val pool = filtered.filter { it.title != excludeTitle }.ifEmpty { filtered }
        return pool.random()
    }

    // === 3. EMAIL ALIAS & PRIVACY GENERATOR ===
    data class EmailAliasResult(
        val plusAlias: String,
        val randomTagAlias: String,
        val domainCatchAll: String,
        val gmailDotVariants: List<String>,
        val isGmail: Boolean,
        val valid: Boolean,
        val error: String? = null,
    )

    fun generateEmailAliases(rawEmail: String, tag: String, seed: Long = System.nanoTime()): EmailAliasResult {
        val cleanEmail = rawEmail.trim().lowercase()
        val at = cleanEmail.indexOf('@')
        if (at <= 0 || at == cleanEmail.length - 1 || !cleanEmail.substring(at + 1).contains(".")) {
            return EmailAliasResult(
                plusAlias = "",
                randomTagAlias = "",
                domainCatchAll = "",
                gmailDotVariants = emptyList(),
                isGmail = false,
                valid = false,
                error = "Enter a valid email address (e.g. alex@gmail.com)"
            )
        }
        val localFull = cleanEmail.substring(0, at)
        val baseLocal = localFull.substringBefore("+").trim()
        val domain = cleanEmail.substring(at + 1).trim()
        val cleanTag = tag.trim().lowercase().replace(Regex("[^a-z0-9]"), "").ifEmpty { "web" }

        val chars = "abcdefghjkmnpqrstuvwxyz23456789"
        val rng = Random(seed)
        val randCode = (1..4).map { chars[rng.nextInt(chars.length)] }.joinToString("")

        val plusAlias = "$baseLocal+$cleanTag@$domain"
        val randomTagAlias = "$baseLocal+${cleanTag.take(10)}-$randCode@$domain"
        val domainCatchAll = "${cleanTag.take(12)}.$randCode@mail.yourdomain.com"

        val isGmail = domain == "gmail.com" || domain == "googlemail.com"
        val dotVariants = if (isGmail) {
            generateGmailDotVariants(baseLocal.replace(".", ""), domain, limit = 4)
        } else {
            emptyList()
        }

        return EmailAliasResult(
            plusAlias = plusAlias,
            randomTagAlias = randomTagAlias,
            domainCatchAll = domainCatchAll,
            gmailDotVariants = dotVariants,
            isGmail = isGmail,
            valid = true
        )
    }

    private fun generateGmailDotVariants(plainLocal: String, domain: String, limit: Int): List<String> {
        if (plainLocal.length < 3) return emptyList()
        val out = linkedSetOf<String>()
        val gaps = plainLocal.length - 1
        // Deterministic spread of single and double dots for neat, readable variants
        for (i in 1..gaps) {
            val candidate = plainLocal.substring(0, i) + "." + plainLocal.substring(i)
            out.add("$candidate@$domain")
            if (out.size >= limit) return out.toList()
        }
        if (gaps >= 3 && out.size < limit) {
            val doubleDot = plainLocal.substring(0, 1) + "." + plainLocal.substring(1, 3) + "." + plainLocal.substring(3)
            out.add("$doubleDot@$domain")
        }
        return out.take(limit)
    }

    // === 4. BILL & TIP SPLITTER ===
    data class SplitResult(
        val subtotal: Double,
        val taxAmount: Double,
        val tipAmount: Double,
        val grandTotal: Double,
        val perPerson: Double,
        val summaryText: String,
    )

    fun calculateSplit(
        billAmount: Double,
        taxPercent: Double,
        tipPercent: Double,
        people: Int,
        roundUp: Boolean,
        currency: String = "$",
    ): SplitResult {
        val safeBill = billAmount.coerceAtLeast(0.0)
        val safePeople = people.coerceIn(1, 50)
        val tax = safeBill * (taxPercent.coerceIn(0.0, 50.0) / 100.0)
        val tip = safeBill * (tipPercent.coerceIn(0.0, 100.0) / 100.0)
        val rawTotal = safeBill + tax + tip
        val rawPer = rawTotal / safePeople
        val perPerson = if (roundUp) ceil(rawPer) else rawPer
        val totalAdjusted = if (roundUp) perPerson * safePeople else rawTotal
        val summary = buildString {
            appendLine("Bill Split Summary")
            appendLine("Subtotal: $currency%.2f".format(safeBill))
            if (taxPercent > 0) appendLine("Tax (%.1f%%): $currency%.2f".format(taxPercent, tax))
            if (tipPercent > 0) appendLine("Tip (%.0f%%): $currency%.2f".format(tipPercent, tip))
            appendLine("Total: $currency%.2f".format(totalAdjusted))
            append("Per person ($safePeople): $currency%.2f".format(perPerson))
        }
        return SplitResult(safeBill, tax, tip, totalAdjusted, perPerson, summary)
    }

    // === 5. SPIN WHEEL PRESETS ===
    val wheelPresets: Map<String, List<String>> = linkedMapOf(
        "Dinner" to listOf("Pizza", "Burgers", "Biryani", "Tacos", "Pasta", "Sushi"),
        "Yes / No" to listOf("Yes!", "No", "Maybe", "Definitely", "Try Later", "Ask Again"),
        "Weekend" to listOf("Movie", "Road Trip", "Gaming", "Sleep In", "Gym", "Cafe"),
        "Truth/Dare" to listOf("Truth", "Dare", "Wildcard", "Compliment", "Challenge", "Skip"),
    )
}
