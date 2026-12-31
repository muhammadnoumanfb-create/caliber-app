package com.example.tools

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.theme.*

enum class ToolCategory(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color,
) {
    EVERYDAY("everyday", "Everyday & Fun", "Fun", "Emojis, challenges, wheel, bills & alerts", Icons.Rounded.Celebration, CatEverydayColor),
    CREATOR("creator", "Creator Studio", "Creator", "Photo deblur, compressor, prompter & SEO", Icons.Rounded.AutoFixHigh, CatCreatorColor),
    PRIVACY("privacy", "Ad & Privacy", "Privacy", "Tracker stripper, aliases, DNS & hosts", Icons.Rounded.GppGood, CatPrivacyColor),
    CRYPTO("crypto", "Crypto", "Crypto", "Tokens, hashes, keys & encryption", Icons.Rounded.EnhancedEncryption, CatCryptoColor),
    CONVERTER("converter", "Converter", "Convert", "Formats, bases, colors & encodings", Icons.Rounded.SwapHoriz, CatConverterColor),
    WEB("web", "Web", "Web", "JWT, URL, OTP, HTTP & headers", Icons.Rounded.Language, CatWebColor),
    MEDIA("media", "Wallpapers & Codes", "Walls / QR", "4K wallpapers, mesh gradients, hub & QR", Icons.Rounded.Wallpaper, CatMediaColor),
    DEVELOPMENT("development", "Development", "Dev", "JSON, SQL, XML, cron, regex & git", Icons.Rounded.Code, CatDevColor),
    NETWORK("network", "Network", "Network", "IPv4/IPv6 subnets, CIDR & MAC", Icons.Rounded.Hub, CatNetworkColor),
    MATH("math", "Math", "Math", "Expressions, ETA, % & benchmarks", Icons.Rounded.Calculate, CatMathColor),
    MEASUREMENT("measurement", "Measurement", "Units", "Stopwatch, temp, units & bandwidth", Icons.Rounded.Speed, CatMeasureColor),
    TEXT("text", "Text", "Text", "Diff, stats, lorem, emoji & slugs", Icons.Rounded.TextFields, CatTextColor),
    DATA("data", "Data", "Data", "IBAN, phone & port utilities", Icons.Rounded.Storage, CatDataColor),
}

data class ToolDefinition(
    val id: String,
    val name: String,
    val description: String,
    val category: ToolCategory,
    val icon: ImageVector,
    val keywords: List<String> = emptyList(),
    val isFeatured: Boolean = false,
)

object ToolCatalog {
    val allTools: List<ToolDefinition> = listOf(
        // === CREATOR STUDIO (7) ===
        ToolDefinition(
            id = "photo_enhancer",
            name = "Photo Enhancer",
            description = "Auto face-safe deblur, low-light rescue, 2× HD upscale & Before/After wipe.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.AutoFixHigh,
            keywords = listOf("blurry", "deblur", "upscale", "sharpen", "quality", "enhance", "hd", "photo", "clean"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "photo_text_editor",
            name = "Photo Text Editor",
            description = "Detect, copy, erase, or edit text inside any photo while keeping the image intact.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.DocumentScanner,
            keywords = listOf("ocr", "text", "edit text", "copy text", "photo", "image", "replace", "scan", "receipt", "screenshot"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "vibe_ringtone_studio",
            name = "Vibe & Ringtone Studio",
            description = "Auto 30s drop cut, Slowed + Reverb, Nightcore, Bass Boost, 8D & Android Ringtone export.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.RingVolume,
            keywords = listOf("ringtone", "slowed", "reverb", "nightcore", "bass boost", "8d", "lofi", "song", "music", "remix", "auto"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "waveform_audio_lab",
            name = "Waveform Audio Lab",
            description = "Mobile audio cutter & FX studio: trim, fades, EQ, reverb, echo, speed, reverse & WAV.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.Tune,
            keywords = listOf("audio", "waveform", "trim", "cut", "eq", "echo", "reverb", "pitch", "speed", "audiomass", "wav", "editor"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "media_link_studio",
            name = "Media Link Studio",
            description = "Direct video/audio link downloader, YouTube cover saver & free public-domain archive.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.DownloadForOffline,
            keywords = listOf("download", "video", "audio", "mp4", "mp3", "archive", "share", "link", "thumbnail", "free"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "video_audio_extractor",
            name = "Video to Audio & Ringtone",
            description = "Extract lossless M4A/WAV audio from local videos, smart 30s trim & set phone ringtone.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.ContentCut,
            keywords = listOf("extract", "video to audio", "mp4 to mp3", "m4a", "ringtone", "trim", "cut", "offline", "local"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "video_frame_grabber",
            name = "4K Video Frame Grabber",
            description = "Extract exact full-res PNG/JPG frames from any video, step frame-by-frame & set wallpaper.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.BurstMode,
            keywords = listOf("frame", "screenshot", "4k", "video", "grabber", "capture", "png", "jpg", "wallpaper", "scrubber", "still"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "looper_beat_pad",
            name = "Beat & Lo-Fi Maker",
            description = "Generate Lo-Fi, Trap 808, Synthwave, Phonk, Afrobeat & Ambient loops with WAV download.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.LibraryMusic,
            keywords = listOf("beat", "lofi", "trap", "phonk", "synthwave", "music", "loop", "generator", "wav", "download"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "voice_memo_studio",
            name = "Voice Studio & FX",
            description = "Record voice offline with Podcast Clean, Deep, Chipmunk, Echo Robot & Hall Reverb.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.Mic,
            keywords = listOf("voice", "record", "mic", "podcast", "deep", "chipmunk", "robot", "changer", "wav"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "pdf_card_maker",
            name = "PDF Studio",
            description = "Combine notes & photos into clean A4 or Letter PDF documents to download or share.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.PictureAsPdf,
            keywords = listOf("pdf", "document", "photo to pdf", "notes", "export", "download", "a4"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "collage_maker",
            name = "Photo Collage Maker",
            description = "Stitch 2–4 photos into crisp square HD collages with custom borders & PNG download.",
            category = ToolCategory.MEDIA,
            icon = Icons.Rounded.GridView,
            keywords = listOf("collage", "grid", "photos", "merge", "instagram", "layout", "png", "download"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "wallpaper_factory",
            name = "Wallpaper Factory",
            description = "9 offline 4K engines: Aurora, Mesh, Particles, Neural, Bokeh, Waves, Dots & Snowflakes.",
            category = ToolCategory.MEDIA,
            icon = Icons.Rounded.Wallpaper,
            keywords = listOf("wallpaper", "4k", "aurora", "bokeh", "waves", "amoled", "background", "set wallpaper", "offline"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "mesh_gradient_studio",
            name = "Mesh Gradient Lab",
            description = "27 smooth live gradient presets with grain, softness & 1-tap Home/Lock apply.",
            category = ToolCategory.MEDIA,
            icon = Icons.Rounded.Gradient,
            keywords = listOf("mesh", "gradient", "wallpaper", "neat", "grain", "background", "4k", "pastel", "amoled"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "pattern_wallpaper_lab",
            name = "Pattern Wallpapers",
            description = "8 crisp geometric styles: Isometric Cubes, Hex, Bauhaus, Arcs, Dots & Waves.",
            category = ToolCategory.MEDIA,
            icon = Icons.Rounded.Texture,
            keywords = listOf("pattern", "geometric", "wallpaper", "isometric", "hex", "bauhaus", "minimal", "background"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "wallpaper_hub",
            name = "Wallpaper Hub",
            description = "Free keyless Bing Daily & Wallhaven portrait feeds + Blur, AMOLED & color filters.",
            category = ToolCategory.MEDIA,
            icon = Icons.Rounded.Public,
            keywords = listOf("wallpaper", "hub", "bing", "wallhaven", "feed", "hd", "filter", "blur", "amoled", "favorites"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "tone_frequency_lab",
            name = "Speaker & Tone Lab",
            description = "165 Hz water/dust speaker cleaner, 432/528 Hz tones, Pink/Brown noise & WAV export.",
            category = ToolCategory.MEASUREMENT,
            icon = Icons.Rounded.VolumeUp,
            keywords = listOf("speaker", "cleaner", "water", "frequency", "hz", "tone", "pink noise", "brown noise", "sleep", "wav"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "image_compressor",
            name = "Image Compressor",
            description = "Resize for YouTube, Reels, Square & export JPEG/WebP/PNG with live size savings.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.PhotoSizeSelectLarge,
            keywords = listOf("compress", "resize", "thumbnail", "webp", "jpeg", "export"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "palette_filter_lab",
            name = "Filter & Palette Lab",
            description = "Apply Teal-Orange, Film, Noir & Golden Hour LUT grades + extract hex palettes.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.FilterVintage,
            keywords = listOf("filter", "lut", "grade", "palette", "colors", "thumbnail")
        ),
        ToolDefinition(
            id = "teleprompter",
            name = "Teleprompter",
            description = "Auto-scrolling script reader with WPM speed, duration calc & mirror rig mode.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.Subtitles,
            keywords = listOf("script", "video", "scroll", "youtube", "reels", "speech"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "safe_zone_guide",
            name = "Safe Zone & Bitrate",
            description = "Shorts/Reels/YouTube UI safe frames plus upload bitrate & file size calculator.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.AspectRatio,
            keywords = listOf("tiktok", "reels", "shorts", "bitrate", "4k", "overlay")
        ),
        ToolDefinition(
            id = "title_hashtag_studio",
            name = "Title SEO & Tags",
            description = "Audit CTR title score, platform char limits & generate formatted hashtag packs.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.TrendingUp,
            keywords = listOf("seo", "youtube", "hashtag", "title", "ctr", "viral")
        ),
        ToolDefinition(
            id = "bpm_timecode_studio",
            name = "BPM & Timecode",
            description = "Tap Tempo BPM, studio reverb/delay ms table & SMPTE 24–60fps timecodes.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.GraphicEq,
            keywords = listOf("bpm", "tap tempo", "audio", "delay", "fps", "smpte")
        ),
        ToolDefinition(
            id = "focus_pomodoro",
            name = "Focus Timer",
            description = "Analog dial Pomodoro, Deep Work & Sprint countdown timer with haptics.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.Timelapse,
            keywords = listOf("pomodoro", "focus", "timer", "productivity", "dial", "study"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "brand_palette_studio",
            name = "Brand Palette Lab",
            description = "Generate 100–900 shades plus Complementary, Analogous & Triadic harmonies.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.ColorLens,
            keywords = listOf("palette", "harmony", "triadic", "brand", "shades", "color")
        ),
        ToolDefinition(
            id = "username_generator",
            name = "Username Generator",
            description = "Generate catchy handles for Instagram, TikTok, YouTube & gaming in 6 vibes.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.AccountCircle,
            keywords = listOf("username", "handle", "social", "instagram", "tiktok", "gaming", "youtube", "name"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "video_script_builder",
            name = "Video Script Lab",
            description = "Build scroll-stopping hooks & structured scripts for Reels, Shorts & YouTube.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.MovieCreation,
            keywords = listOf("video", "script", "hook", "youtube", "reel", "shorts", "content", "outline"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "thumbnail_lab",
            name = "Thumbnail Text Lab",
            description = "Design high-CTR 16:9 covers & export real 1280×720 HD PNG thumbnails.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.BurstMode,
            keywords = listOf("thumbnail", "cover", "youtube", "ctr", "banner", "png", "export", "video"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "caption_hashtag_lab",
            name = "Caption & Hashtags",
            description = "Format clean spaced captions with CTA & curated hashtag packs in 8 niches.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.Tag,
            keywords = listOf("caption", "hashtag", "instagram", "tiktok", "post", "cta", "creator"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "chapter_maker",
            name = "YouTube Chapters",
            description = "Sort timestamps, check 0:00 & 10s gap rules, and copy description chapters.",
            category = ToolCategory.CREATOR,
            icon = Icons.Rounded.Schedule,
            keywords = listOf("chapter", "timestamp", "youtube", "description", "video", "timeline")
        ),
        ToolDefinition(
            id = "vcard_qr_studio",
            name = "vCard Contact QR",
            description = "Build scannable offline business card QR codes that add contacts directly.",
            category = ToolCategory.MEDIA,
            icon = Icons.Rounded.ContactPage,
            keywords = listOf("vcard", "contact", "business card", "qr", "share")
        ),
        ToolDefinition(
            id = "device_diagnostics",
            name = "Hardware Lab",
            description = "Live screen Hz, DPI, CPU cores, RAM, storage & battery temp telemetry.",
            category = ToolCategory.MEASUREMENT,
            icon = Icons.Rounded.DeveloperBoard,
            keywords = listOf("device", "specs", "ram", "cpu", "hz", "battery", "dpi", "info"),
            isFeatured = true
        ),

        // === AD & PRIVACY SHIELD (2) ===
        ToolDefinition(
            id = "clean_link_stripper",
            name = "Link Tracker Cleaner",
            description = "Strip utm_, fbclid, gclid, YouTube si & IG tracking params from any URL.",
            category = ToolCategory.PRIVACY,
            icon = Icons.Rounded.CleaningServices,
            keywords = listOf("privacy", "tracker", "clean", "youtube", "url", "utm", "strip"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "dns_hosts_shield",
            name = "Ad-Shield DNS & Hosts",
            description = "Private DNS ad-block setup guide plus hosts, uBlock & AdGuard list generator.",
            category = ToolCategory.PRIVACY,
            icon = Icons.Rounded.GppGood,
            keywords = listOf("adblock", "ads", "dns", "adguard", "hosts", "ublock", "privacy", "youtube"),
            isFeatured = true
        ),

        // === CRYPTO (9) ===
        ToolDefinition(
            id = "token_generator",
            name = "Token Generator",
            description = "Generate random secure strings with custom charsets and entropy readout.",
            category = ToolCategory.CRYPTO,
            icon = Icons.Rounded.Key,
            keywords = listOf("password", "random", "secret", "api key", "token", "entropy"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "hash_text",
            name = "Hash Text",
            description = "Compute MD5, SHA-1, SHA-224, SHA-256, SHA-384, and SHA-512 digests.",
            category = ToolCategory.CRYPTO,
            icon = Icons.Rounded.Tag,
            keywords = listOf("md5", "sha1", "sha256", "sha512", "checksum", "digest"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "password_hash",
            name = "Password Hasher",
            description = "Salted PBKDF2-HMAC-SHA256 hashing and verification (bcrypt-style workflow).",
            category = ToolCategory.CRYPTO,
            icon = Icons.Rounded.Password,
            keywords = listOf("bcrypt", "pbkdf2", "salt", "verify", "hash", "kdf")
        ),
        ToolDefinition(
            id = "uuid_generator",
            name = "UUIDs Generator",
            description = "Generate bulk UUID v1, v4, v7 (time-sortable), or NIL identifiers.",
            category = ToolCategory.CRYPTO,
            icon = Icons.Rounded.Fingerprint,
            keywords = listOf("guid", "v4", "v7", "v1", "unique", "identifier")
        ),
        ToolDefinition(
            id = "encrypt_decrypt",
            name = "Encrypt / Decrypt",
            description = "AES-256-GCM authenticated encryption & decryption using a passphrase.",
            category = ToolCategory.CRYPTO,
            icon = Icons.Rounded.Lock,
            keywords = listOf("aes", "gcm", "cipher", "decrypt", "encrypt", "crypto")
        ),
        ToolDefinition(
            id = "rsa_key_pair",
            name = "RSA Key Pair",
            description = "Generate 1024, 2048, or 4096-bit PEM public & private RSA keys offline.",
            category = ToolCategory.CRYPTO,
            icon = Icons.Rounded.VpnKey,
            keywords = listOf("rsa", "pem", "ssh", "public key", "private key", "asymmetric")
        ),
        ToolDefinition(
            id = "password_strength",
            name = "Password Analyser",
            description = "Measure entropy bits, crack time estimates, and weakness warnings.",
            category = ToolCategory.CRYPTO,
            icon = Icons.Rounded.Shield,
            keywords = listOf("strength", "entropy", "crack time", "security", "audit")
        ),

        // === CONVERTER (11) ===
        ToolDefinition(
            id = "date_time_converter",
            name = "Date-Time Converter",
            description = "Convert Unix timestamps, ISO 8601, RFC 2822, UTC, and relative times.",
            category = ToolCategory.CONVERTER,
            icon = Icons.Rounded.AccessTime,
            keywords = listOf("unix", "epoch", "timestamp", "iso", "utc", "date")
        ),
        ToolDefinition(
            id = "integer_base_converter",
            name = "Base Converter",
            description = "Convert arbitrarily large integers across bases 2 to 36 (Bin/Oct/Dec/Hex).",
            category = ToolCategory.CONVERTER,
            icon = Icons.Rounded.Numbers,
            keywords = listOf("binary", "hex", "octal", "decimal", "radix", "base64", "bigint")
        ),
        ToolDefinition(
            id = "roman_numeral_converter",
            name = "Roman Numerals",
            description = "Bidirectional conversion between Arabic numbers and Roman numerals.",
            category = ToolCategory.CONVERTER,
            icon = Icons.Rounded.HistoryEdu,
            keywords = listOf("roman", "arabic", "numeral", "iv", "mmxxvi")
        ),
        ToolDefinition(
            id = "base64_string",
            name = "Base64 Converter",
            description = "Encode & decode Base64 strings with standard or URL-safe alphabet.",
            category = ToolCategory.CONVERTER,
            icon = Icons.Rounded.SyncAlt,
            keywords = listOf("b64", "encode", "decode", "url-safe", "utf8"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "color_converter",
            name = "Color Converter",
            description = "Convert HEX, RGB, HSL, HSV, CMYK with an interactive 3D color cube.",
            category = ToolCategory.CONVERTER,
            icon = Icons.Rounded.Palette,
            keywords = listOf("hex", "rgb", "hsl", "hsv", "cmyk", "3d", "cube", "swatch"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "case_converter",
            name = "Case Converter",
            description = "Transform text to camel, Pascal, snake, kebab, CONSTANT, Title & more.",
            category = ToolCategory.CONVERTER,
            icon = Icons.Rounded.TextFormat,
            keywords = listOf("camelcase", "snake_case", "kebab", "uppercase", "lowercase")
        ),
        ToolDefinition(
            id = "text_to_binary",
            name = "ASCII Binary",
            description = "Convert text bidirectionally into 8-bit binary, hexadecimal, or decimal bytes.",
            category = ToolCategory.CONVERTER,
            icon = Icons.Rounded.Memory,
            keywords = listOf("ascii", "bits", "bytes", "0101", "hex")
        ),
        ToolDefinition(
            id = "json_yaml_toml",
            name = "JSON ↔ YAML / TOML / CSV",
            description = "Convert structured data between JSON, YAML, TOML, XML, and CSV offline.",
            category = ToolCategory.CONVERTER,
            icon = Icons.Rounded.DataObject,
            keywords = listOf("yaml", "toml", "csv", "xml", "json", "interchange"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "list_converter",
            name = "List Converter",
            description = "Sort, deduplicate, trim, reverse, quote, wrap, and change delimiters.",
            category = ToolCategory.CONVERTER,
            icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
            keywords = listOf("csv", "dedupe", "sort", "lines", "delimiter", "array")
        ),

        // === WEB (10) ===
        ToolDefinition(
            id = "url_encoder",
            name = "URL Encoder / Decoder",
            description = "Percent-encode or decode query components and full URLs.",
            category = ToolCategory.WEB,
            icon = Icons.Rounded.Link,
            keywords = listOf("uri", "percent", "encode", "decode", "query")
        ),
        ToolDefinition(
            id = "html_entities",
            name = "HTML Entities",
            description = "Escape or unescape HTML special characters and numeric entities.",
            category = ToolCategory.WEB,
            icon = Icons.Rounded.Html,
            keywords = listOf("xss", "escape", "unescape", "amp", "lt", "gt")
        ),
        ToolDefinition(
            id = "url_parser",
            name = "URL Parser",
            description = "Break any URL into protocol, host, port, path, hash & query params.",
            category = ToolCategory.WEB,
            icon = Icons.Rounded.TravelExplore,
            keywords = listOf("uri", "host", "query", "parameters", "scheme")
        ),
        ToolDefinition(
            id = "jwt_parser",
            name = "JWT Parser & Verify",
            description = "Decode JWT header/payload, inspect exp/iat claims & verify HS256.",
            category = ToolCategory.WEB,
            icon = Icons.Rounded.Badge,
            keywords = listOf("jwt", "bearer", "token", "claims", "hs256", "auth"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "otp_code_generator",
            name = "OTP Generator (TOTP)",
            description = "Offline RFC 6238 TOTP 2FA authenticator code generator with live timer.",
            category = ToolCategory.WEB,
            icon = Icons.Rounded.PhonelinkLock,
            keywords = listOf("totp", "2fa", "mfa", "authenticator", "otp", "base32")
        ),
        ToolDefinition(
            id = "http_status_codes",
            name = "HTTP Status Codes",
            description = "Searchable 1xx–5xx HTTP response code reference with meanings.",
            category = ToolCategory.WEB,
            icon = Icons.Rounded.Http,
            keywords = listOf("404", "500", "200", "301", "rest", "api", "status")
        ),
        ToolDefinition(
            id = "user_agent_parser",
            name = "User-Agent Parser",
            description = "Detect browser, version, OS, engine, and device type offline.",
            category = ToolCategory.WEB,
            icon = Icons.Rounded.Devices,
            keywords = listOf("browser", "chrome", "safari", "os", "ua")
        ),
        ToolDefinition(
            id = "mime_types",
            name = "MIME Types",
            description = "Lookup MIME Content-Types and file extensions instantaneously.",
            category = ToolCategory.WEB,
            icon = Icons.Rounded.Description,
            keywords = listOf("content-type", "extension", "pdf", "json", "header")
        ),
        ToolDefinition(
            id = "meta_tag_generator",
            name = "Meta Tag Generator",
            description = "Build SEO, Open Graph, and Twitter Card HTML meta tags live.",
            category = ToolCategory.WEB,
            icon = Icons.Rounded.Share,
            keywords = listOf("seo", "open graph", "og", "twitter", "html", "social")
        ),

        // === IMAGES & CODES (4) ===
        ToolDefinition(
            id = "qr_code_generator",
            name = "QR Code Generator",
            description = "Generate, download & share sharp offline QR codes with custom colors & ECC.",
            category = ToolCategory.MEDIA,
            icon = Icons.Rounded.QrCode2,
            keywords = listOf("qr", "barcode", "scan", "matrix", "ecc"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "wifi_qr_generator",
            name = "Wi-Fi QR Generator",
            description = "Create scannable Wi-Fi connect QR codes for WPA/WEP/Open networks.",
            category = ToolCategory.MEDIA,
            icon = Icons.Rounded.WifiPassword,
            keywords = listOf("wifi", "ssid", "qr", "wpa2", "share")
        ),
        ToolDefinition(
            id = "svg_placeholder",
            name = "SVG Placeholder",
            description = "Design customizable SVG mockup placeholders with instant XML copy.",
            category = ToolCategory.MEDIA,
            icon = Icons.Rounded.Image,
            keywords = listOf("svg", "placeholder", "mockup", "wireframe", "vector")
        ),
        ToolDefinition(
            id = "contrast_checker",
            name = "Contrast Checker",
            description = "Check WCAG 2.1 AA/AAA color contrast ratios for text accessibility.",
            category = ToolCategory.MEDIA,
            icon = Icons.Rounded.Contrast,
            keywords = listOf("wcag", "a11y", "accessibility", "luminance", "color")
        ),

        // === DEVELOPMENT (11) ===
        ToolDefinition(
            id = "json_formatter",
            name = "JSON Formatter",
            description = "Validate, prettify, sort keys, minify, and inspect JSON metrics.",
            category = ToolCategory.DEVELOPMENT,
            icon = Icons.Rounded.IntegrationInstructions,
            keywords = listOf("json", "prettify", "minify", "validate", "beautify"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "json_diff",
            name = "JSON Diff",
            description = "Structural deep diff comparing added, removed, and modified keys.",
            category = ToolCategory.DEVELOPMENT,
            icon = Icons.Rounded.Difference,
            keywords = listOf("json", "compare", "diff", "patch", "delta")
        ),
        ToolDefinition(
            id = "sql_formatter",
            name = "SQL Formatter",
            description = "Prettify, uppercase keywords, indent, or minify SQL queries offline.",
            category = ToolCategory.DEVELOPMENT,
            icon = Icons.Rounded.TableChart,
            keywords = listOf("sql", "postgres", "mysql", "sqlite", "query", "format")
        ),
        ToolDefinition(
            id = "crontab_generator",
            name = "Crontab Generator",
            description = "Parse cron schedules into English and preview next 5 execution times.",
            category = ToolCategory.DEVELOPMENT,
            icon = Icons.Rounded.EventRepeat,
            keywords = listOf("cron", "schedule", "crontab", "timer", "linux"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "regex_tester",
            name = "Regex Tester",
            description = "Test regular expressions live with highlighted matches & capture groups.",
            category = ToolCategory.DEVELOPMENT,
            icon = Icons.Rounded.FindInPage,
            keywords = listOf("regex", "regexp", "match", "group", "pattern")
        ),
        ToolDefinition(
            id = "chmod_calculator",
            name = "Chmod Calculator",
            description = "Visual Unix permission matrix producing octal, symbolic & CLI commands.",
            category = ToolCategory.DEVELOPMENT,
            icon = Icons.Rounded.Terminal,
            keywords = listOf("chmod", "755", "644", "unix", "linux", "permissions")
        ),
        ToolDefinition(
            id = "docker_run_compose",
            name = "Docker Run → Compose",
            description = "Convert docker run CLI commands into clean docker-compose.yml files.",
            category = ToolCategory.DEVELOPMENT,
            icon = Icons.Rounded.Inventory2,
            keywords = listOf("docker", "compose", "yaml", "container", "devops")
        ),
        ToolDefinition(
            id = "git_cheatsheet",
            name = "Git Cheat Sheet",
            description = "Searchable Git commands library organized by workflow with 1-tap copy.",
            category = ToolCategory.DEVELOPMENT,
            icon = Icons.Rounded.AccountTree,
            keywords = listOf("git", "branch", "rebase", "stash", "commit", "merge")
        ),
        ToolDefinition(
            id = "keycode_info",
            name = "ASCII / Keycode Info",
            description = "Inspect any character's decimal, hex, octal, binary & escape codes.",
            category = ToolCategory.DEVELOPMENT,
            icon = Icons.Rounded.Keyboard,
            keywords = listOf("ascii", "char", "keycode", "utf", "hex", "decimal")
        ),

        // === NETWORK (5) ===
        ToolDefinition(
            id = "ipv4_subnet_calculator",
            name = "IPv4 Subnet Calc",
            description = "Calculate CIDR mask, broadcast, wildcard, usable range & host count.",
            category = ToolCategory.NETWORK,
            icon = Icons.Rounded.Router,
            keywords = listOf("cidr", "ip", "subnet", "mask", "netmask", "broadcast"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "ipv4_address_converter",
            name = "IPv4 Converter",
            description = "Convert dotted IPv4 between decimal, hex, binary & IPv6-mapped form.",
            category = ToolCategory.NETWORK,
            icon = Icons.Rounded.Lan,
            keywords = listOf("ip", "binary", "hex", "ipv6", "int32")
        ),
        ToolDefinition(
            id = "mac_address_generator",
            name = "MAC Generator",
            description = "Generate random unicast MAC addresses with custom OUI prefix & format.",
            category = ToolCategory.NETWORK,
            icon = Icons.Rounded.SettingsEthernet,
            keywords = listOf("mac", "oui", "ethernet", "random", "hardware")
        ),
        ToolDefinition(
            id = "mac_address_lookup",
            name = "MAC Vendor Lookup",
            description = "Offline OUI prefix lookup covering major hardware manufacturers.",
            category = ToolCategory.NETWORK,
            icon = Icons.Rounded.Search,
            keywords = listOf("mac", "vendor", "oui", "apple", "intel", "cisco")
        ),

        // === MATH (4) ===
        ToolDefinition(
            id = "math_evaluator",
            name = "Math Evaluator",
            description = "Scientific expression evaluator with trig, logs, powers & constants.",
            category = ToolCategory.MATH,
            icon = Icons.Rounded.Functions,
            keywords = listOf("calculator", "sin", "cos", "sqrt", "expression", "pi")
        ),
        ToolDefinition(
            id = "eta_calculator",
            name = "ETA Calculator",
            description = "Estimate completion time and duration from total items & throughput.",
            category = ToolCategory.MATH,
            icon = Icons.Rounded.Timer,
            keywords = listOf("eta", "progress", "download", "duration", "estimate")
        ),
        ToolDefinition(
            id = "percentage_calculator",
            name = "Percentage Calc",
            description = "Compute X% of Y, ratio percentage, and percentage change instantly.",
            category = ToolCategory.MATH,
            icon = Icons.Rounded.Percent,
            keywords = listOf("percent", "increase", "decrease", "discount", "ratio")
        ),
        ToolDefinition(
            id = "benchmark_builder",
            name = "Benchmark Builder",
            description = "Compare sample timings with mean, median, std dev & visual bar charts.",
            category = ToolCategory.MATH,
            icon = Icons.Rounded.BarChart,
            keywords = listOf("stats", "mean", "median", "ops", "latency", "chart")
        ),

        // === MEASUREMENT (4) ===
        ToolDefinition(
            id = "chronometer",
            name = "Chronometer",
            description = "Precision millisecond stopwatch with lap splits and fastest/slowest tags.",
            category = ToolCategory.MEASUREMENT,
            icon = Icons.Rounded.AvTimer,
            keywords = listOf("stopwatch", "timer", "lap", "split", "clock")
        ),
        ToolDefinition(
            id = "temperature_converter",
            name = "Temperature Converter",
            description = "Live sync across Celsius, Fahrenheit, Kelvin, Rankine & Newton.",
            category = ToolCategory.MEASUREMENT,
            icon = Icons.Rounded.Thermostat,
            keywords = listOf("celsius", "fahrenheit", "kelvin", "temp", "heat")
        ),
        ToolDefinition(
            id = "unit_converter",
            name = "Unit Converter",
            description = "Convert Length, Mass, Storage, Speed, Area, Volume, Time & Pressure.",
            category = ToolCategory.MEASUREMENT,
            icon = Icons.Rounded.Straighten,
            keywords = listOf("bytes", "gb", "kg", "miles", "meters", "liters", "psi")
        ),
        ToolDefinition(
            id = "bandwidth_converter",
            name = "Bandwidth & Transfer",
            description = "Convert bps/Mbps/Gbps/MB/s and calculate exact file download times.",
            category = ToolCategory.MEASUREMENT,
            icon = Icons.Rounded.NetworkCheck,
            keywords = listOf("mbps", "gbps", "download", "transfer", "speed")
        ),

        // === TEXT (6) ===
        ToolDefinition(
            id = "lorem_ipsum",
            name = "Lorem Ipsum",
            description = "Generate placeholder paragraphs, sentences, or words instantly.",
            category = ToolCategory.TEXT,
            icon = Icons.Rounded.Subject,
            keywords = listOf("placeholder", "dummy", "lipsum", "copy", "text")
        ),
        ToolDefinition(
            id = "text_statistics",
            name = "Text Statistics",
            description = "Characters, words, sentences, read time, byte size & top keywords.",
            category = ToolCategory.TEXT,
            icon = Icons.Rounded.Analytics,
            keywords = listOf("word count", "chars", "reading time", "frequency")
        ),
        ToolDefinition(
            id = "string_obfuscator",
            name = "String Obfuscator",
            description = "Redact secrets or emails while preserving start/end chars and spaces.",
            category = ToolCategory.TEXT,
            icon = Icons.Rounded.VisibilityOff,
            keywords = listOf("mask", "redact", "secret", "hide", "privacy")
        ),
        ToolDefinition(
            id = "text_diff",
            name = "Text Diff",
            description = "Line-by-line LCS diff viewer highlighting added and removed lines.",
            category = ToolCategory.TEXT,
            icon = Icons.AutoMirrored.Rounded.CompareArrows,
            keywords = listOf("diff", "compare", "patch", "lines", "changes")
        ),
        ToolDefinition(
            id = "slug_generator",
            name = "Slug & Numeronym",
            description = "Generate URL-safe slugs and i18n-style numeronyms from any phrase.",
            category = ToolCategory.TEXT,
            icon = Icons.Rounded.ShortText,
            keywords = listOf("slug", "url", "kebab", "i18n", "a11y", "numeronym")
        ),

        // === DATA (4) ===
        ToolDefinition(
            id = "random_address_gen",
            name = "Address Generator",
            description = "Synthetic placeholder addresses & phones for 12 countries (forms & QA testing).",
            category = ToolCategory.DATA,
            icon = Icons.Rounded.LocationOn,
            keywords = listOf("address", "country", "zip", "postal", "fake", "test", "form", "placeholder", "random"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "phone_parser",
            name = "Phone Parser",
            description = "Parse country codes and format E.164, international & RFC 3966 numbers.",
            category = ToolCategory.DATA,
            icon = Icons.Rounded.Call,
            keywords = listOf("phone", "e164", "country", "tel", "format")
        ),
        ToolDefinition(
            id = "iban_validator",
            name = "IBAN Validator",
            description = "ISO 13616 MOD-97 IBAN checksum validation, formatting & breakdown.",
            category = ToolCategory.DATA,
            icon = Icons.Rounded.AccountBalance,
            keywords = listOf("iban", "bank", "mod97", "swift", "validate")
        ),
        ToolDefinition(
            id = "random_port_generator",
            name = "Random Port Generator",
            description = "Generate conflict-free random ports + search well-known IANA ports.",
            category = ToolCategory.DATA,
            icon = Icons.Rounded.SettingsInputComponent,
            keywords = listOf("port", "tcp", "udp", "iana", "8080", "443")
        ),

        // === EVERYDAY & FUN (8) ===
        ToolDefinition(
            id = "emoji_generator",
            name = "Emoji & Vibe Lab",
            description = "300+ searchable emojis, custom combos, text decorator & 24 kaomoji faces.",
            category = ToolCategory.EVERYDAY,
            icon = Icons.Rounded.SentimentVerySatisfied,
            keywords = listOf("emoji", "combo", "vibe", "kaomoji", "story", "caption", "search", "decorate"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "fancy_fonts_studio",
            name = "Fancy Fonts Studio",
            description = "Convert any text into 27+ copy-paste Unicode fonts for bios & captions.",
            category = ToolCategory.EVERYDAY,
            icon = Icons.Rounded.FontDownload,
            keywords = listOf("font", "fonts", "fancy", "cursive", "bold", "italic", "unicode", "bio", "style", "instagram"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "symbol_bio_builder",
            name = "Bio Symbols & Lines",
            description = "Aesthetic stars, arrows, borders & caption dividers ready to tap-copy.",
            category = ToolCategory.EVERYDAY,
            icon = Icons.Rounded.AutoAwesome,
            keywords = listOf("symbol", "divider", "border", "bio", "star", "arrow", "instagram", "tiktok")
        ),
        ToolDefinition(
            id = "coin_dice_oracle",
            name = "Dice, Coin & Cards",
            description = "Animated coin flip, multi-dice roller (d4–d20) & random card draw.",
            category = ToolCategory.EVERYDAY,
            icon = Icons.Rounded.Style,
            keywords = listOf("dice", "coin", "flip", "card", "random", "roll", "game", "fun")
        ),
        ToolDefinition(
            id = "challenge_generator",
            name = "Challenge Generator",
            description = "Daily fun mini-challenges for fitness, focus, creativity & friends.",
            category = ToolCategory.EVERYDAY,
            icon = Icons.Rounded.EmojiEvents,
            keywords = listOf("challenge", "dare", "daily", "fun", "quest", "habit", "game"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "decision_wheel",
            name = "Spin Wheel Maker",
            description = "Interactive animated spinning wheel to decide dinner, movies & dares.",
            category = ToolCategory.EVERYDAY,
            icon = Icons.Rounded.Casino,
            keywords = listOf("wheel", "spin", "random", "decide", "picker", "choice", "fun"),
            isFeatured = true
        ),
        ToolDefinition(
            id = "bill_splitter",
            name = "Bill & Tip Splitter",
            description = "Split restaurant or trip bills with tax, tip, rounding & share text.",
            category = ToolCategory.EVERYDAY,
            icon = Icons.Rounded.ReceiptLong,
            keywords = listOf("bill", "tip", "split", "restaurant", "friends", "money", "share")
        ),
        ToolDefinition(
            id = "daily_reminder_studio",
            name = "Reminders & Alerts",
            description = "Send instant offline notifications & schedule daily reminder alerts.",
            category = ToolCategory.EVERYDAY,
            icon = Icons.Rounded.NotificationsActive,
            keywords = listOf("notification", "reminder", "alarm", "alert", "daily", "habit"),
            isFeatured = true
        ),

        // === PRIVACY EXTRA ===
        ToolDefinition(
            id = "email_alias_tool",
            name = "Email Alias Tool",
            description = "Create plus-tag, random privacy & Gmail dot-trick email aliases offline.",
            category = ToolCategory.PRIVACY,
            icon = Icons.Rounded.AlternateEmail,
            keywords = listOf("email", "mail", "alias", "gmail", "spam", "privacy", "plus", "dot"),
            isFeatured = true
        ),
    )

    private val byId = allTools.associateBy { it.id }

    fun getById(id: String): ToolDefinition? = byId[id]

    fun search(query: String, category: ToolCategory?): List<ToolDefinition> {
        val q = query.trim().lowercase()
        return allTools.filter { tool ->
            val catOk = category == null || tool.category == category
            if (!catOk) return@filter false
            if (q.isEmpty()) return@filter true
            tool.name.lowercase().contains(q) ||
                tool.description.lowercase().contains(q) ||
                tool.category.label.lowercase().contains(q) ||
                tool.keywords.any { it.lowercase().contains(q) }
        }
    }

    fun countByCategory(category: ToolCategory): Int = allTools.count { it.category == category }
}
