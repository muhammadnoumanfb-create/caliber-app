package com.example.tools

import kotlin.random.Random

object FontsAndEmojiEngines {

    // === 1. EXPANDED EMOJI CATALOG (300+ curated emojis across 14 moods) ===
    data class EmojiEntry(val emoji: String, val mood: String, val tags: String)

    val emojiMoodPacks: Map<String, List<Pair<String, String>>> = linkedMapOf(
        "Happy" to listOf(
            "😄" to "smile grin happy", "😁" to "beam joy teeth", "😊" to "blush warm",
            "🥳" to "party celebrate", "🤩" to "starstruck amazed", "😎" to "cool sunglasses",
            "😇" to "angel wholesome", "🤗" to "hug warm", "🙌" to "hands celebrate yay",
            "✨" to "sparkles shine", "🌟" to "glow star", "☀️" to "sun bright",
            "🌈" to "rainbow vibe", "🎉" to "confetti pop", "💛" to "yellow heart",
            "💫" to "dizzy magic", "🥰" to "love smile", "😆" to "laugh fun",
            "👏" to "clap bravo", "🫶" to "heart hands", "🌻" to "sunflower sunny",
            "🦋" to "butterfly free", "🍀" to "clover lucky", "🎊" to "party ball"
        ),
        "Hype" to listOf(
            "🔥" to "fire hot lit", "🚀" to "rocket launch moon", "⚡" to "lightning bolt energy",
            "💯" to "hundred perfect", "🏆" to "trophy win champion", "👑" to "crown king queen",
            "💥" to "boom impact", "🎯" to "target bullseye", "💪" to "muscle strong flex",
            "📈" to "chart growth up", "🔊" to "loud hype sound", "🥇" to "gold medal first",
            "💎" to "diamond gem rare", "🦁" to "lion bold king", "⚔️" to "swords battle",
            "🚨" to "siren alert breaking", "🎸" to "guitar rock", "🏎️" to "race car speed",
            "🦅" to "eagle soar", "☄️" to "comet streak", "🧨" to "firecracker", "🎬" to "action movie"
        ),
        "Chill" to listOf(
            "☕" to "coffee morning", "🍵" to "tea matcha calm", "🎧" to "headphones music",
            "🌿" to "leaf plant green", "🛋️" to "couch cozy", "🌙" to "moon night",
            "☁️" to "cloud soft sky", "😌" to "relieved peace", "🪴" to "potted plant",
            "🕯️" to "candle glow", "🌊" to "wave ocean", "📖" to "book read",
            "Rain" to "rain", "🌧️" to "rain cozy", "🛌" to "sleep rest bed",
            "🧸" to "teddy soft", "🪟" to "window view", "🌌" to "milky way stars",
            "🍃" to "breeze leaf", "🫖" to "teapot", "🧘" to "meditate zen", "🌅" to "sunrise calm"
        ).filter { it.first != "Rain" },
        "Love" to listOf(
            "❤️" to "red heart love", "💕" to "two hearts", "💖" to "sparkling heart",
            "💗" to "growing heart", "💘" to "cupid arrow", "💝" to "ribbon heart",
            "💓" to "heartbeat", "💞" to "revolving hearts", "💌" to "love letter",
            "🌹" to "rose flower", "🌷" to "tulip bloom", "🥰" to "hearts smile",
            "😘" to "kiss love", "😍" to "heart eyes", "🫶" to "heart hands",
            "🤍" to "white heart pure", "🖤" to "black heart", "💜" to "purple heart",
            "🩵" to "light blue heart", "🩷" to "pink heart", "💍" to "ring forever", "🧸" to "cute bear"
        ),
        "Funny" to listOf(
            "😂" to "laugh cry lol", "🤣" to "rofl lmao", "😭" to "sob dramatic",
            "💀" to "skull dead funny", "🤡" to "clown joke", "🤪" to "zany goofy",
            "😜" to "wink tongue", "🙄" to "eyeroll mood", "😬" to "awkward grimace",
            "🫠" to "melting hot oops", "🫡" to "salute respect", "🫣" to "peek shy",
            "🤨" to "sus eyebrow", "🤓" to "nerd glasses", "🤠" to "cowboy yeehaw",
            "🙈" to "monkey eyes", "🙊" to "monkey mouth", "🐸" to "frog tea meme",
            "🍿" to "popcorn drama", "🥴" to "woozy silly", "😵‍💫" to "spiral dizzy", "🤌" to "chef kiss"
        ),
        "Work" to listOf(
            "💻" to "laptop code dev", "📝" to "memo write notes", "⏰" to "alarm clock",
            "📊" to "chart data stats", "🧠" to "brain smart focus", "✅" to "check done",
            "📌" to "pin note", "🗂️" to "folder files", "💡" to "idea lightbulb",
            "🛠️" to "tools build fix", "📅" to "calendar plan", "📧" to "email inbox",
            "🔍" to "search find", "⚙️" to "gear settings", "📎" to "paperclip attach",
            "🚀" to "ship launch", "⏳" to "hourglass wait", "🧾" to "receipt bill",
            "🖨️" to "print office", "🗂" to "organize", "🧑‍💻" to "developer", "📈" to "metrics"
        ),
        "Food" to listOf(
            "🍕" to "pizza slice", "🍔" to "burger", "🍟" to "fries", "🌮" to "taco",
            "🌯" to "burrito", "🍜" to "ramen noodles", "🍣" to "sushi", "🍝" to "pasta",
            "🍛" to "curry rice", "🥗" to "salad fresh", "🥑" to "avocado", "🍩" to "donut",
            "🍪" to "cookie", "🍰" to "cake slice", "🧁" to "cupcake", "🍦" to "ice cream",
            "🍓" to "strawberry", "🍉" to "watermelon", "🥭" to "mango", "🧋" to "boba tea",
            "🥐" to "croissant", "🍫" to "chocolate", "🍿" to "popcorn", "🥞" to "pancakes"
        ),
        "Travel" to listOf(
            "✈️" to "plane flight", "🗺️" to "map world", "🏔️" to "mountain peak",
            "🏖️" to "beach sand", "📸" to "camera photo", "🧳" to "luggage trip",
            "🚗" to "car roadtrip", "🌅" to "sunset horizon", "🏕️" to "camping tent",
            "🧭" to "compass explore", "🌴" to "palm tree island", "🌍" to "earth globe",
            "🗽" to "city landmark", "🗼" to "tokyo tower", "🚂" to "train rail",
            "⛵" to "sailboat sea", "🎡" to "ferris wheel", "🏜️" to "desert dunes",
            "🌋" to "volcano", "🌉" to "bridge night", "🎫" to "ticket boarding", "🛵" to "scooter"
        ),
        "Gaming" to listOf(
            "🎮" to "controller game", "🕹️" to "joystick arcade", "👾" to "alien retro",
            "⚔️" to "sword rpg", "🛡️" to "shield tank", "🎲" to "dice board",
            "🏆" to "trophy clutch", "💀" to "ko eliminated", "🔥" to "streak",
            "🎧" to "headset mic", "⭐" to "star score", "🧩" to "puzzle",
            "🏹" to "bow archer", "🪄" to "magic wand", "🐉" to "dragon boss",
            "💣" to "bomb action", "🛸" to "ufo scifi", "🤖" to "robot bot",
            "🪙" to "coin loot", "♟️" to "chess strategy", "🎴" to "card deck", "🖥️" to "pc setup"
        ),
        "Nature" to listOf(
            "🌿" to "herb leaf", "🌲" to "pine forest", "🌳" to "tree oak", "🌸" to "cherry blossom",
            "🌺" to "hibiscus", "🌹" to "rose", "🌻" to "sunflower", "🌼" to "daisy",
            "🍁" to "maple autumn", "🍂" to "fallen leaf", "🍄" to "mushroom", "🌵" to "cactus",
            "🌊" to "ocean wave", "⛰️" to "mountain", "🌦️" to "sun rain", "❄️" to "snowflake",
            "🌈" to "rainbow", "🌙" to "crescent moon", "⭐" to "star", "🌞" to "sun face",
            "🪨" to "rock stone", "🔥" to "campfire"
        ),
        "Animals" to listOf(
            "🐶" to "dog puppy", "🐱" to "cat kitty", "🐼" to "panda cute", "🦊" to "fox clever",
            "🦁" to "lion roar", "🐯" to "tiger bold", "🐻" to "bear", "🐨" to "koala",
            "🐸" to "frog", "🐧" to "penguin", "🦉" to "owl night", "🦅" to "eagle",
            "🐬" to "dolphin", "🐳" to "whale ocean", "🦋" to "butterfly", "🐝" to "bee honey",
            "🐢" to "turtle slow", "🦄" to "unicorn magic", "🐺" to "wolf", "🐰" to "bunny rabbit",
            "🐙" to "octopus", "🦖" to "dino trex"
        ),
        "Space" to listOf(
            "🚀" to "rocket", "🛸" to "ufo", "🌙" to "moon", "🌕" to "full moon",
            "⭐" to "star", "🌟" to "glowing star", "💫" to "shooting star", "☄️" to "comet",
            "🌌" to "galaxy", "🪐" to "saturn planet", "🌍" to "earth", "☀️" to "sun",
            "🌑" to "new moon", "🌠" to "night star", "🔭" to "telescope", "👨‍🚀" to "astronaut",
            "✨" to "stardust", "⚡" to "plasma bolt", "👽" to "alien", "🛰️" to "satellite"
        ),
        "Sports" to listOf(
            "⚽" to "football soccer", "🏀" to "basketball", "🏈" to "american football",
            "⚾" to "baseball", "🎾" to "tennis", "🏐" to "volleyball", "🏏" to "cricket",
            "🏓" to "ping pong", "🏸" to "badminton", "🥊" to "boxing", "🏋️" to "gym weights",
            "🏃" to "running", "🚴" to "cycling", "🏊" to "swimming", "🥇" to "first medal",
            "🏆" to "cup champion", "🎯" to "darts", "Skate" to "s", "🛹" to "skateboard",
            "⛷️" to "ski snow", "🎳" to "bowling", "♟️" to "chess"
        ).filter { it.first != "Skate" },
        "Aesthetic" to listOf(
            "✨" to "sparkle", "🤍" to "white heart", "🕊️" to "dove peace", "🌙" to "moon",
            "☁️" to "cloud", "🌸" to "blossom", "🦋" to "butterfly", "🎀" to "ribbon bow",
            "🪞" to "mirror", "🕯️" to "candle", "🫧" to "bubbles", "🐚" to "shell",
            "🦢" to "swan", "🍓" to "strawberry", "🍵" to "matcha", "📸" to "film cam",
            "🎞️" to "film strip", "💌" to "letter", "🧸" to "plushie", "🌷" to "tulip",
            "💿" to "cd disc", "🪩" to "disco ball"
        ),
    )

    val allEmojiEntries: List<EmojiEntry> by lazy {
        emojiMoodPacks.flatMap { (mood, list) ->
            list.map { (e, tags) -> EmojiEntry(e, mood, tags) }
        }
    }

    val expandedKaomoji: List<Pair<String, String>> = listOf(
        "Yay" to "(•̀ᴗ•́)و", "Shrug" to "¯\\_(ツ)_/¯", "Fight" to "(ง •̀_•́)ง",
        "Hug" to "(づ｡◕‿‿◕｡)づ", "Happy" to "(*^▽^*)", "Sparkle" to "(✧ω✧)",
        "Cool" to "( •_•)>⌐■-■", "Flip" to "(╯°□°)╯︵ ┻━┻", "Fix" to "┬─┬ノ( º _ ºノ)",
        "Cute" to "(｡♥‿♥｡)", "Think" to "(・_・ヾ", "Wave" to "( ^_^)／",
        "Cat" to "(=^･ω･^=)", "Bear" to "ʕ•ᴥ•ʔ", "Wink" to "(^_−)☆",
        "Blush" to "(⁄ ⁄•⁄ω⁄•⁄ ⁄)", "Cry" to "(╥﹏╥)", "Sleep" to "(－_－) zzZ",
        "Magic" to "(∩^o^)⊃━☆ﾟ.*", "Salute" to "(￣^￣)ゞ", "Love" to "♡(ӦｖӦ｡)",
        "Smug" to "(¬‿¬)", "Shock" to "(⊙_⊙;)", "Cheer" to "ヽ(>∀<☆)ノ",
    )

    fun generateEmojiCombo(
        mood: String,
        length: Int,
        separator: String,
        uniqueOnly: Boolean,
        seed: Long = System.nanoTime()
    ): String {
        val pool = (emojiMoodPacks[mood] ?: emojiMoodPacks.values.flatten()).map { it.first }.distinct()
        val rng = Random(seed)
        val count = length.coerceIn(2, 12)
        val picked = if (uniqueOnly) {
            pool.shuffled(rng).take(count.coerceAtMost(pool.size))
        } else {
            List(count) { pool[rng.nextInt(pool.size)] }
        }
        return picked.joinToString(separator)
    }

    fun decorateTextWithEmojis(text: String, mood: String, betweenWords: Boolean, seed: Long = System.nanoTime()): String {
        val clean = text.trim()
        if (clean.isEmpty()) return ""
        val pool = (emojiMoodPacks[mood] ?: emojiMoodPacks.values.flatten()).map { it.first }
        val rng = Random(seed)
        val left = pool[rng.nextInt(pool.size)]
        val right = pool[rng.nextInt(pool.size)]
        return if (betweenWords) {
            val words = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
            buildString {
                append("$left ")
                words.forEachIndexed { idx, w ->
                    append(w)
                    if (idx < words.lastIndex) append(" ${pool[rng.nextInt(pool.size)]} ")
                }
                append(" $right")
            }
        } else {
            "$left $clean $right"
        }
    }

    fun searchEmojis(query: String, mood: String): List<EmojiEntry> {
        val q = query.trim().lowercase()
        val source = if (mood == "All") allEmojiEntries.distinctBy { it.emoji } else {
            emojiMoodPacks[mood].orEmpty().map { EmojiEntry(it.first, mood, it.second) }
        }
        if (q.isEmpty()) return source
        return source.filter {
            it.emoji.contains(q) || it.mood.lowercase().contains(q) || it.tags.contains(q)
        }
    }

    // === 2. FANCY UNICODE FONTS ENGINE (26 Copy-Pasteable Fonts) ===
    data class FancyFontStyle(
        val id: String,
        val name: String,
        val category: String, // Bold/Italic, Aesthetic, Bubbles, Effects
        val transform: (String) -> String,
    )

    private fun mapAlphaDigits(
        input: String,
        upperStart: Int? = null,
        lowerStart: Int? = null,
        digitStart: Int? = null,
        exceptions: Map<Char, Int> = emptyMap()
    ): String = buildString(input.length * 2) {
        for (ch in input) {
            val ex = exceptions[ch]
            when {
                ex != null -> appendCodePoint(ex)
                ch in 'A'..'Z' && upperStart != null -> appendCodePoint(upperStart + (ch - 'A'))
                ch in 'a'..'z' && lowerStart != null -> appendCodePoint(lowerStart + (ch - 'a'))
                ch in '0'..'9' && digitStart != null -> appendCodePoint(digitStart + (ch - '0'))
                else -> append(ch)
            }
        }
    }

    private fun mapTable(input: String, table: Map<Char, String>): String = buildString(input.length * 2) {
        for (ch in input) {
            append(table[ch] ?: ch.toString())
        }
    }

    private fun addCombining(input: String, mark: Char): String = buildString(input.length * 2) {
        for (ch in input) {
            append(ch)
            if (!ch.isWhitespace()) append(mark)
        }
    }

    private val scriptExceptions = mapOf(
        'B' to 0x212C, 'E' to 0x2130, 'F' to 0x2131, 'H' to 0x210B, 'I' to 0x2110,
        'L' to 0x2112, 'M' to 0x2133, 'R' to 0x211B, 'e' to 0x212F, 'g' to 0x210A, 'o' to 0x2134
    )
    private val italicExceptions = mapOf('h' to 0x210E)
    private val frakturExceptions = mapOf(
        'C' to 0x212D, 'H' to 0x210C, 'I' to 0x2111, 'R' to 0x211C, 'Z' to 0x2128
    )
    private val doubleStruckExceptions = mapOf(
        'C' to 0x2102, 'H' to 0x210D, 'N' to 0x2115, 'P' to 0x2119, 'Q' to 0x211A, 'R' to 0x211D, 'Z' to 0x2124
    )

    private val smallCapsMap = mapOf(
        'a' to "ᴀ", 'b' to "ʙ", 'c' to "ᴄ", 'd' to "ᴅ", 'e' to "ᴇ", 'f' to "ꜰ", 'g' to "ɢ",
        'h' to "ʜ", 'i' to "ɪ", 'j' to "ᴊ", 'k' to "ᴋ", 'l' to "ʟ", 'm' to "ᴍ", 'n' to "ɴ",
        'o' to "ᴏ", 'p' to "ᴘ", 'q' to "ǫ", 'r' to "ʀ", 's' to "ꜱ", 't' to "ᴛ", 'u' to "ᴜ",
        'v' to "ᴠ", 'w' to "ᴡ", 'x' to "x", 'y' to "ʏ", 'z' to "ᴢ"
    )

    private val superscriptMap = mapOf(
        'a' to "ᵃ", 'b' to "ᵇ", 'c' to "ᶜ", 'd' to "ᵈ", 'e' to "ᵉ", 'f' to "ᶠ", 'g' to "ᵍ",
        'h' to "ʰ", 'i' to "ⁱ", 'j' to "ʲ", 'k' to "ᵏ", 'l' to "ˡ", 'm' to "ᵐ", 'n' to "ⁿ",
        'o' to "ᵒ", 'p' to "ᵖ", 'q' to "q", 'r' to "ʳ", 's' to "ˢ", 't' to "ᵗ", 'u' to "ᵘ",
        'v' to "ᵛ", 'w' to "ʷ", 'x' to "ˣ", 'y' to "ʸ", 'z' to "ᶻ",
        '0' to "⁰", '1' to "¹", '2' to "²", '3' to "³", '4' to "⁴",
        '5' to "⁵", '6' to "⁶", '7' to "⁷", '8' to "⁸", '9' to "⁹"
    )

    private val upsideDownMap = mapOf(
        'a' to "ɐ", 'b' to "q", 'c' to "ɔ", 'd' to "p", 'e' to "ǝ", 'f' to "ɟ", 'g' to "ƃ",
        'h' to "ɥ", 'i' to "ᴉ", 'j' to "ɾ", 'k' to "ʞ", 'l' to "l", 'm' to "ɯ", 'n' to "u",
        'o' to "o", 'p' to "d", 'q' to "b", 'r' to "ɹ", 's' to "s", 't' to "ʇ", 'u' to "n",
        'v' to "ʌ", 'w' to "ʍ", 'x' to "x", 'y' to "ʎ", 'z' to "z",
        'A' to "∀", 'B' to "𐐒", 'C' to "Ɔ", 'D' to "ᗡ", 'E' to "Ǝ", 'F' to "Ⅎ", 'G' to "פ",
        'H' to "H", 'I' to "I", 'J' to "ſ", 'K' to "ʞ", 'L' to "˥", 'M' to "W", 'N' to "N",
        'O' to "O", 'P' to "Ԁ", 'Q' to "Q", 'R' to "ᴚ", 'S' to "S", 'T' to "⊥", 'U' to "∩",
        'V' to "Λ", 'W' to "M", 'X' to "X", 'Y' to "⅄", 'Z' to "Z",
        '1' to "Ɩ", '2' to "ᄅ", '3' to "Ɛ", '4' to "ㄣ", '5' to "ϛ", '6' to "9", '7' to "ㄥ",
        '8' to "8", '9' to "6", '0' to "0", '!' to "¡", '?' to "¿", '.' to "˙", ',' to "'"
    )

    private val filledCircleChars = ('A'..'Z').zip(
        listOf("🅐","🅑","🅒","🅓","🅔","🅕","🅖","🅗","🅘","🅙","🅚","🅛","🅜","🅝","🅞","🅟","🅠","🅡","🅢","🅣","🅤","🅥","🅦","🅧","🅨","🅩")
    ).toMap()

    private val squareChars = ('A'..'Z').zip(
        listOf("🄰","🄱","🄲","🄳","🄴","🄵","🄶","🄷","🄸","🄹","🄺","🄻","🄼","🄽","🄾","🄿","🅀","🅁","🅂","🅃","🅄","🅅","🅆","🅇","🅈","🅉")
    ).toMap()

    private val filledSquareChars = ('A'..'Z').zip(
        listOf("🅰","🅱","🅲","🅳","🅴","🅵","🅶","🅷","🅸","🅹","🅺","🅻","🅼","🅽","🅾","🅿","🆀","🆁","🆂","🆃","🆄","🆅","🆆","🆇","🆈","🆉")
    ).toMap()

    private fun toFullwidth(input: String): String = buildString(input.length) {
        for (ch in input) {
            when {
                ch == ' ' -> append('\u3000')
                ch.code in 0x21..0x7E -> append((ch.code + 0xFEE0).toChar())
                else -> append(ch)
            }
        }
    }

    val fancyFonts: List<FancyFontStyle> = listOf(
        FancyFontStyle("bold_serif", "Bold Serif", "Bold/Italic") { mapAlphaDigits(it, 0x1D400, 0x1D41A, 0x1D7CE) },
        FancyFontStyle("italic_serif", "Italic Serif", "Bold/Italic") { mapAlphaDigits(it, 0x1D434, 0x1D44E, exceptions = italicExceptions) },
        FancyFontStyle("bold_italic_serif", "Bold Italic", "Bold/Italic") { mapAlphaDigits(it, 0x1D468, 0x1D482) },
        FancyFontStyle("bold_sans", "Bold Sans", "Bold/Italic") { mapAlphaDigits(it, 0x1D5D4, 0x1D5EE, 0x1D7EC) },
        FancyFontStyle("italic_sans", "Italic Sans", "Bold/Italic") { mapAlphaDigits(it, 0x1D608, 0x1D622) },
        FancyFontStyle("bold_italic_sans", "Bold Italic Sans", "Bold/Italic") { mapAlphaDigits(it, 0x1D63C, 0x1D656) },
        FancyFontStyle("script", "Script Cursive", "Aesthetic") { mapAlphaDigits(it, 0x1D49C, 0x1D4B6, exceptions = scriptExceptions) },
        FancyFontStyle("bold_script", "Bold Script", "Aesthetic") { mapAlphaDigits(it, 0x1D4D0, 0x1D4EA) },
        FancyFontStyle("fraktur", "Gothic Fraktur", "Aesthetic") { mapAlphaDigits(it, 0x1D504, 0x1D51E, exceptions = frakturExceptions) },
        FancyFontStyle("bold_fraktur", "Bold Gothic", "Aesthetic") { mapAlphaDigits(it, 0x1D56C, 0x1D586) },
        FancyFontStyle("double_struck", "Double Struck", "Aesthetic") { mapAlphaDigits(it, 0x1D538, 0x1D552, 0x1D7D8, doubleStruckExceptions) },
        FancyFontStyle("mono", "Monospace", "Bold/Italic") { mapAlphaDigits(it, 0x1D670, 0x1D68A, 0x1D7F6) },
        FancyFontStyle("small_caps", "Small Caps", "Aesthetic") { mapTable(it.lowercase(), smallCapsMap) },
        FancyFontStyle("superscript", "Tiny Superscript", "Aesthetic") { mapTable(it.lowercase(), superscriptMap) },
        FancyFontStyle("fullwidth", "Vaporwave Wide", "Aesthetic") { toFullwidth(it) },
        FancyFontStyle("circled", "Bubble Circled", "Bubbles") {
            buildString {
                for (ch in it) {
                    when (ch) {
                        in 'A'..'Z' -> appendCodePoint(0x24B6 + (ch - 'A'))
                        in 'a'..'z' -> appendCodePoint(0x24D0 + (ch - 'a'))
                        in '1'..'9' -> appendCodePoint(0x2460 + (ch - '1'))
                        '0' -> append('⓪')
                        else -> append(ch)
                    }
                }
            }
        },
        FancyFontStyle("filled_circled", "Dark Bubbles", "Bubbles") { mapTable(it.uppercase(), filledCircleChars) },
        FancyFontStyle("squared", "Outlined Squares", "Bubbles") { mapTable(it.uppercase(), squareChars) },
        FancyFontStyle("filled_squared", "Solid Squares", "Bubbles") { mapTable(it.uppercase(), filledSquareChars) },
        FancyFontStyle("wide_spaced", "Airy Spaced", "Effects") { it.toCharArray().joinToString(" ") },
        FancyFontStyle("dotted_spaced", "Dot Spaced", "Effects") { it.trim().replace(Regex("\\s+"), " ").toCharArray().joinToString("·") },
        FancyFontStyle("strikethrough", "Strikethrough", "Effects") { addCombining(it, '\u0336') },
        FancyFontStyle("underline", "Underline", "Effects") { addCombining(it, '\u0332') },
        FancyFontStyle("double_underline", "Double Underline", "Effects") { addCombining(it, '\u0333') },
        FancyFontStyle("slash_glitch", "Slash Overlay", "Effects") { addCombining(it, '\u0338') },
        FancyFontStyle("upside_down", "Upside Down", "Effects") { mapTable(it.reversed(), upsideDownMap) },
        FancyFontStyle("sparkle_cursive", "Sparkle Bio", "Aesthetic") { "✧･ﾟ: *✧ ${mapAlphaDigits(it, 0x1D4D0, 0x1D4EA)} ✧*:･ﾟ✧" },
    )

    val framePresets: List<Triple<String, String, String>> = listOf(
        Triple("None", "", ""),
        Triple("Stars", "★ ", " ★"),
        Triple("Sparkles", "✨ ", " ✨"),
        Triple("Brackets", "『 ", " 』"),
        Triple("Bold Box", "【 ", " 】"),
        Triple("Hearts", "♡ ", " ♡"),
        Triple("Bolt", "⚡ ", " ⚡"),
        Triple("Corners", "「 ", " 」"),
    )

    // === 3. BIO SYMBOLS & DIVIDERS ===
    val symbolCategories: Map<String, List<String>> = linkedMapOf(
        "Stars" to listOf("★", "☆", "✦", "✧", "✩", "✪", "✫", "✬", "✭", "✮", "✯", "✰", "✶", "✷", "✸", "✹", "✺", "※", "⋆", "✵"),
        "Hearts" to listOf("♡", "♥", "❤", "❣", "❥", "❦", "❧", "ღ", "დ", "დ", "ෆ", "৫", "۵").distinct(),
        "Arrows" to listOf("→", "←", "↑", "↓", "↗", "↘", "➜", "➤", "➣", "➢", "»", "«", "▸", "▹", "▶", "►", "⇄", "↺", "↷", "⟶"),
        "Checks" to listOf("✓", "✔", "☑", "✗", "✘", "✖", "✕", "◎", "◉", "○", "●", "◆", "◇", "■", "□", "▪", "▫", "▲", "△", "▼"),
        "Music" to listOf("♪", "♫", "♬", "♩", "♭", "♮", "♯", "𝄞", "▁", "▂", "▃", "▄", "▅", "▆", "▇", "█"),
        "Math/Tech" to listOf("∞", "≈", "≠", "≤", "≥", "±", "×", "÷", "π", "Ω", "∑", "√", "°", "™", "®", "©", "§", "¶", "⌘", "⌥"),
    )

    val bioDividers: List<String> = listOf(
        "──────────────",
        "━━━━━━ ★ ━━━━━━",
        "•°•°•°•°•°•°•°•",
        "✧･ﾟ: *✧･ﾟ:* *:･ﾟ✧*:･ﾟ✧",
        "꧁༺ ✦ ༻꧂",
        "◦•●◉✿ ✿◉●•◦",
        "▀▄▀▄▀▄▀▄▀▄▀▄",
        "· · ─────── ·𖥸· ─────── · ·",
        "══════════════",
        "⋆ ˚｡⋆୨୧˚　˚୨୧⋆｡˚ ⋆",
        "▬▬▬▬▬▬▬▬▬▬",
        "┊　┊　┊　☆",
    )

    // === 4. DICE, COIN & CARD ORACLE ===
    val cardSuits = listOf("♠", "♥", "♦", "♣")
    val cardRanks = listOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")

    fun drawRandomCard(seed: Long = System.nanoTime()): Pair<String, Boolean> {
        val rng = Random(seed)
        val suit = cardSuits[rng.nextInt(cardSuits.size)]
        val rank = cardRanks[rng.nextInt(cardRanks.size)]
        val isRed = suit == "♥" || suit == "♦"
        return "$rank$suit" to isRed
    }

    fun rollDice(count: Int, sides: Int, seed: Long = System.nanoTime()): List<Int> {
        val rng = Random(seed)
        return List(count.coerceIn(1, 10)) { rng.nextInt(1, sides.coerceAtLeast(2) + 1) }
    }
}
