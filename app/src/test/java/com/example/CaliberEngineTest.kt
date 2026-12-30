package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.tools.ArchiveMediaType
import com.example.tools.AudioDspEngine
import com.example.tools.AudioEditParams
import com.example.tools.ConverterEngines
import com.example.tools.DirectUrlMediaEngine
import com.example.tools.LocalVideoAudioExtractor
import com.example.tools.OpenMediaArchiveClient
import com.example.tools.CreatorAndPrivacyEngines
import com.example.tools.CreatorLabEngines
import com.example.tools.CryptoEngines
import com.example.tools.EverydayFunEngines
import com.example.tools.FontsAndEmojiEngines
import com.example.tools.MediaLinkEngine
import com.example.tools.MediaPlatform
import com.example.tools.MusicAndStudioEngines
import com.example.tools.NetworkMathTextDataEngines
import com.example.tools.PhotoTextEditorEngine
import com.example.tools.TextRegion
import com.example.tools.ToolCatalog
import com.example.tools.ToolCategory
import com.example.tools.PatternStyle
import com.example.tools.VibePreset
import com.example.tools.WallpaperEngine
import com.example.tools.WallpaperFilterParams
import com.example.tools.WallpaperHubClient
import com.example.tools.WallpaperStyle
import com.example.tools.WebAndDevEngines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CaliberEngineTest {

    @Test
    fun `app name and tool catalog integrity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Caliber", context.getString(R.string.app_name))
        assertEquals(100, ToolCatalog.allTools.size)
        assertEquals(13, ToolCategory.entries.size)
        assertEquals(
            ToolCatalog.allTools.size,
            ToolCatalog.allTools.map { it.id }.toSet().size
        )
        assertTrue(ToolCatalog.search("dns", null).any { it.id == "dns_hosts_shield" })
        assertTrue(ToolCatalog.search("deblur", ToolCategory.CREATOR).any { it.id == "photo_enhancer" })
        assertTrue(ToolCatalog.search("ocr", ToolCategory.CREATOR).any { it.id == "photo_text_editor" })
        assertTrue(ToolCatalog.search("ringtone", ToolCategory.CREATOR).any { it.id == "vibe_ringtone_studio" })
        assertTrue(ToolCatalog.search("audiomass", ToolCategory.CREATOR).any { it.id == "waveform_audio_lab" })
        assertTrue(ToolCatalog.search("download", ToolCategory.CREATOR).any { it.id == "media_link_studio" })
        assertTrue(ToolCatalog.search("extract", ToolCategory.CREATOR).any { it.id == "video_audio_extractor" })
        assertTrue(ToolCatalog.search("beat", ToolCategory.CREATOR).any { it.id == "looper_beat_pad" })
        assertTrue(ToolCatalog.search("voice", ToolCategory.CREATOR).any { it.id == "voice_memo_studio" })
        assertTrue(ToolCatalog.search("pdf", ToolCategory.CREATOR).any { it.id == "pdf_card_maker" })
        assertTrue(ToolCatalog.search("collage", ToolCategory.MEDIA).any { it.id == "collage_maker" })
        assertTrue(ToolCatalog.search("aurora", ToolCategory.MEDIA).any { it.id == "wallpaper_factory" })
        assertTrue(ToolCatalog.search("mesh", ToolCategory.MEDIA).any { it.id == "mesh_gradient_studio" })
        assertTrue(ToolCatalog.search("pattern", ToolCategory.MEDIA).any { it.id == "pattern_wallpaper_lab" })
        assertTrue(ToolCatalog.search("wallhaven", ToolCategory.MEDIA).any { it.id == "wallpaper_hub" })
        assertTrue(ToolCatalog.search("speaker", ToolCategory.MEASUREMENT).any { it.id == "tone_frequency_lab" })
        // Confirm redundant/niche tools were removed cleanly
        listOf(
            "emoji_picker", "email_normalizer", "text_to_nato", "ipv6_ula_generator", "text_to_unicode",
            "ulid_generator", "hmac_generator", "xml_formatter", "ipv4_range_expander", "basic_auth_generator"
        ).forEach { retired ->
            assertEquals("Expected $retired to be removed", null, ToolCatalog.getById(retired))
        }
        assertTrue(ToolCatalog.search("alias", ToolCategory.PRIVACY).any { it.id == "email_alias_tool" })
        assertTrue(ToolCatalog.search("wheel", ToolCategory.EVERYDAY).any { it.id == "decision_wheel" })
        assertTrue(ToolCatalog.search("font", ToolCategory.EVERYDAY).any { it.id == "fancy_fonts_studio" })
        assertTrue(ToolCatalog.search("address", ToolCategory.DATA).any { it.id == "random_address_gen" })
        assertTrue(ToolCatalog.search("username", ToolCategory.CREATOR).any { it.id == "username_generator" })
        assertTrue(ToolCatalog.search("thumbnail", ToolCategory.CREATOR).any { it.id == "thumbnail_lab" })
        assertTrue(ToolCatalog.search("chapter", ToolCategory.CREATOR).any { it.id == "chapter_maker" })
    }

    @Test
    fun `crypto and id engines`() {
        val hash = CryptoEngines.hashText("Caliber", "SHA-256", "HEX_LOWER")
        assertEquals(64, hash.length)
        val (token, entropy) = CryptoEngines.generateToken(24, true, true, true, false)
        assertEquals(24, token.length)
        assertTrue(entropy > 100.0)
        assertEquals("00000000-0000-0000-0000-000000000000", CryptoEngines.generateUuid("NIL"))
        assertEquals(36, CryptoEngines.generateUuid("V7").length)
    }

    @Test
    fun `converter engines including nested toml fix`() {
        assertEquals("MCMLXXXIV", ConverterEngines.arabicToRoman(1984).getOrThrow())
        assertEquals(1984, ConverterEngines.romanToArabic("MCMLXXXIV").getOrThrow())
        assertTrue(ConverterEngines.romanToArabic("IIII").isFailure)

        val toml = ConverterEngines.jsonToToml(
            """{"app":"Caliber","tools":81,"meta":{"offline":true}}"""
        ).getOrThrow()
        assertTrue(toml.contains("app = \"Caliber\""))
        assertTrue(toml.contains("[meta]"))
        assertTrue(toml.contains("offline = true"))

        val color = ConverterEngines.parseHexColor("#E04826").getOrThrow()
        assertEquals(224, color.r)
        assertEquals(72, color.g)
        assertEquals(38, color.b)
        val contrast = ConverterEngines.wcagContrastRatio(color, ConverterEngines.fromRgb(255, 255, 255))
        assertTrue(contrast > 3.0)
    }

    @Test
    fun `web and dev engines handle edge cases safely`() {
        assertEquals("<Caliber & Tools>", WebAndDevEngines.unescapeHtml("&lt;Caliber &amp; Tools&gt;"))
        // Oversized numeric entity must not throw NumberFormatException
        val huge = "&#999999999999;"
        assertEquals(huge, WebAndDevEngines.unescapeHtml(huge))
        assertEquals("€", WebAndDevEngines.unescapeHtml("&#x20AC;"))

        val cronOk = WebAndDevEngines.describeCron("0 9 * * 1-5")
        assertTrue(cronOk.isSuccess)
        assertEquals(5, cronOk.getOrThrow().second.size)
        assertTrue(WebAndDevEngines.describeCron("0 9 * * 5-1").isFailure)
        assertTrue(WebAndDevEngines.describeCron("0 9 * * 1-2-3").isFailure)
        assertTrue(WebAndDevEngines.parseJwt("not-a-jwt", "").isFailure)
    }

    @Test
    fun `network math text and data engines`() {
        val subnet = NetworkMathTextDataEngines.calculateSubnet("192.168.1.10/24").getOrThrow()
        assertEquals("192.168.1.0", subnet.network)
        assertEquals("192.168.1.255", subnet.broadcast)
        assertEquals(254L, subnet.usableHosts)
        assertTrue(subnet.isPrivate)

        assertEquals(14.0, NetworkMathTextDataEngines.evaluateExpression("2 + 3 * 4").getOrThrow(), 1e-6)
        assertTrue(NetworkMathTextDataEngines.validateIban("DE89370400440532013000").valid)
        assertFalse(NetworkMathTextDataEngines.validateIban("DE89370400440532013001").valid)
        assertEquals("hello-caliber-studio", NetworkMathTextDataEngines.slugify("Hello Caliber Studio!"))
    }

    @Test
    fun `creator and privacy engines`() {
        val clean = CreatorAndPrivacyEngines.stripTrackingParams(
            "https://example.com/watch?v=abc123&utm_source=ig&fbclid=xyz"
        ).getOrThrow()
        assertEquals("https://example.com/watch?v=abc123", clean.cleanedUrl)
        assertEquals(2, clean.removedParams.size)

        val ublock = CreatorAndPrivacyEngines.buildHostsBlocklist(
            listOf("doubleclick.net", "DOUBLECLICK.NET", "invalid"),
            "uBlock"
        )
        assertEquals("||doubleclick.net^", ublock)

        val audit = CreatorAndPrivacyEngines.auditCreatorTitle("7 Honest Offline Editing Tips: Fast Guide 2026")
        assertTrue(audit.score >= 85)
        assertEquals("00:01:00:00", CreatorAndPrivacyEngines.formatSmpte(60.0, 24))
        assertEquals("500.0 ms", CreatorAndPrivacyEngines.delayTimesMs(120.0)["1/4 Quarter Note"])

        // Auto photo diagnosis & face-safe enhancer pipeline
        val sample = CreatorAndPrivacyEngines.createSampleBlurryBitmap()
        val diag = CreatorAndPrivacyEngines.analyzePhoto(sample)
        assertTrue(diag.summary.isNotBlank())
        val enhanced = CreatorAndPrivacyEngines.enhancePhoto(
            source = sample,
            mode = CreatorAndPrivacyEngines.EnhanceMode.AUTO,
            strength = 0.75f,
            upscale2x = true,
            diagnosis = diag
        )
        assertEquals(sample.width * 2, enhanced.width)
        assertEquals(sample.height * 2, enhanced.height)
    }

    @Test
    fun `everyday fun and email alias engines`() {
        val combo = EverydayFunEngines.generateEmojiCombo("Happy", 5, seed = 42L)
        assertEquals(5, combo.split(" ").size)

        val (story, prompt) = EverydayFunEngines.generateEmojiStory(seed = 7L)
        assertTrue(story.contains("→"))
        assertTrue(prompt.isNotBlank())

        val ch = EverydayFunEngines.pickChallenge("Fitness", "Easy")
        assertEquals("Fitness", ch.category)

        val alias = EverydayFunEngines.generateEmailAliases("alexrivera@gmail.com", "Shop!", seed = 99L)
        assertTrue(alias.valid)
        assertEquals("alexrivera+shop@gmail.com", alias.plusAlias)
        assertTrue(alias.isGmail)
        assertTrue(alias.gmailDotVariants.isNotEmpty())
        assertFalse(EverydayFunEngines.generateEmailAliases("not-an-email", "shop").valid)

        val split = EverydayFunEngines.calculateSplit(100.0, taxPercent = 10.0, tipPercent = 10.0, people = 4, roundUp = false)
        assertEquals(120.0, split.grandTotal, 1e-6)
        assertEquals(30.0, split.perPerson, 1e-6)
    }

    @Test
    fun `fancy fonts and expanded emoji engines`() {
        assertTrue(FontsAndEmojiEngines.fancyFonts.size >= 25)
        FontsAndEmojiEngines.fancyFonts.forEach { font ->
            val out = font.transform("Caliber 2026")
            assertTrue("Font ${font.id} returned blank", out.isNotBlank())
        }
        val boldSerif = FontsAndEmojiEngines.fancyFonts.first { it.id == "bold_serif" }.transform("ABC")
        assertTrue(boldSerif != "ABC")

        assertTrue(FontsAndEmojiEngines.allEmojiEntries.size >= 250)
        assertTrue(FontsAndEmojiEngines.searchEmojis("pizza", "All").any { it.emoji == "🍕" })
        val combo = FontsAndEmojiEngines.generateEmojiCombo("Happy", 6, " • ", uniqueOnly = true, seed = 11L)
        assertEquals(6, combo.split(" • ").size)
        val decorated = FontsAndEmojiEngines.decorateTextWithEmojis("Hello World", "Hype", betweenWords = true, seed = 3L)
        assertTrue(decorated.contains("Hello") && decorated.contains("World"))

        val dice = FontsAndEmojiEngines.rollDice(4, 6, seed = 5L)
        assertEquals(4, dice.size)
        assertTrue(dice.all { it in 1..6 })
        assertTrue(FontsAndEmojiEngines.drawRandomCard(seed = 8L).first.isNotBlank())
    }

    @Test
    fun `creator lab address username script caption and chapter engines`() {
        assertEquals(12, CreatorLabEngines.countryNames.size)
        CreatorLabEngines.countryNames.forEach { country ->
            val addr = CreatorLabEngines.generateAddress(country, seed = 42L)
            assertEquals(country, addr.country)
            assertTrue(addr.street.isNotBlank() && addr.postalCode.isNotBlank() && addr.phone.isNotBlank())
            assertTrue(addr.formattedBlock.contains(country))
        }

        val handles = CreatorLabEngines.generateUsernames("Nova Craft!", "Tech/Dev", includeNumbers = true, useSeparator = true, seed = 7L)
        assertEquals(12, handles.size)
        assertEquals(12, handles.toSet().size)
        assertTrue(handles.all { it.length in 1..24 })

        val script = CreatorLabEngines.buildVideoScript("fast mobile editing", "Short / Reel")
        assertEquals(3, script.hooks.size)
        assertTrue(script.fullScript.contains("fast mobile editing"))

        val caption = CreatorLabEngines.formatCreatorCaption("Line 1\n\nLine 2", "Tech", tagCount = 4, addCta = true)
        assertTrue(caption.contains("Line 1\n\nLine 2"))
        assertTrue(caption.contains("#tech"))
        assertTrue(caption.contains("Save this for later"))

        val validChapters = CreatorLabEngines.parseAndValidateChapters(
            "1:20 Main Tip\n0:00 Intro\n2:45 Wrap Up"
        )
        assertTrue(validChapters.valid)
        assertEquals(3, validChapters.count)
        assertTrue(validChapters.formatted.startsWith("0:00 Intro"))

        val invalidChapters = CreatorLabEngines.parseAndValidateChapters(
            "0:10 Start Too Late\n0:15 Too Close"
        )
        assertFalse(invalidChapters.valid)
        assertTrue(invalidChapters.issues.size >= 3)
    }

    @Test
    fun `photo text editor preserves untouched pixels and samples colors accurately`() {
        val sample = PhotoTextEditorEngine.createSamplePosterBitmap()
        assertEquals(1080, sample.width)
        assertEquals(720, sample.height)

        // Build a deterministic bitmap with bright paper background, dark text stroke, and orange marker outside
        val bg = android.graphics.Color.rgb(246, 243, 236)
        val ink = android.graphics.Color.rgb(22, 21, 19)
        val marker = android.graphics.Color.rgb(224, 72, 38)
        val bmp = android.graphics.Bitmap.createBitmap(200, 120, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(bg)
        for (x in 30..100) for (y in 35..45) bmp.setPixel(x, y, ink)
        bmp.setPixel(180, 100, marker)

        val box = android.graphics.Rect(25, 25, 110, 60)
        val colors = PhotoTextEditorEngine.analyzeRegionColors(bmp, box)
        assertEquals(bg, colors.bgColor)
        assertEquals(ink, colors.fgColor)

        val editedRegion = TextRegion(
            id = 1,
            originalText = "OLD",
            editedText = "NEW",
            bounds = box,
            bgColor = colors.bgColor,
            fgColor = colors.fgColor,
            padPx = 3
        )
        val rendered = PhotoTextEditorEngine.renderEditedBitmap(bmp, listOf(editedRegion))
        // Pixels outside the edited bounding box MUST remain identical
        assertEquals(marker, rendered.getPixel(180, 100))
        assertEquals(bg, rendered.getPixel(5, 5))

        // Nearly flat angle snaps to 0; clear slight tilt is preserved
        assertEquals(0f, PhotoTextEditorEngine.estimateAngleDegrees(listOf(0f to 0f, 100f to 1f)), 0.01f)
        assertTrue(PhotoTextEditorEngine.estimateAngleDegrees(listOf(0f to 0f, 100f to 12f)) > 5f)
    }

    @Test
    fun `audio dsp engine finds peak drop applies slowed reverb and exports valid wav`() {
        val demo = AudioDspEngine.createDemoTrack(sampleRate = 8000)
        assertTrue(demo.durationSec > 40f)

        val (bestStart, bestEnd) = AudioDspEngine.findBestWindow(demo.samples, demo.sampleRate, 20f)
        assertTrue("Expected drop after quiet intro, got $bestStart", bestStart >= 9f)
        assertEquals(20f, bestEnd - bestStart, 0.25f)

        val peaks = AudioDspEngine.computeWaveformPeaks(demo.samples, 64)
        assertEquals(64, peaks.size)
        assertTrue(peaks.all { it in 0f..1f })

        val preset = VibePreset.SLOWED_REVERB
        val mix = AudioDspEngine.processAudio(
            demo,
            AudioEditParams(
                startSec = 12f,
                endSec = 14f,
                speed = preset.speed,
                bassDb = preset.bassDb,
                reverbWet = preset.reverbWet,
                spatial8D = true,
                normalize = true
            )
        )
        assertTrue(mix.durationSec > 2.2f) // slowed down from 2.0s
        val wav = AudioDspEngine.encodeStereoWavBytes(mix.left, mix.right, mix.sampleRate)
        assertEquals("RIFF", String(wav.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals("WAVE", String(wav.copyOfRange(8, 12), Charsets.US_ASCII))
        assertTrue(wav.size > 44)
    }

    @Test
    fun `media link engine extracts urls inspects platforms and builds yt-dlp commands`() {
        val extracted = MediaLinkEngine.extractFirstUrl("Check this out! https://youtu.be/dQw4w9WgXcQ?t=42 awesome")
        assertEquals("https://youtu.be/dQw4w9WgXcQ?t=42", extracted)

        val yt = MediaLinkEngine.inspectLink(extracted).getOrThrow()
        assertEquals(MediaPlatform.YOUTUBE, yt.platform)
        assertEquals("dQw4w9WgXcQ", yt.videoId)
        assertEquals("42", yt.startTimestamp)
        assertTrue(yt.publicThumbnailUrl?.contains("dQw4w9WgXcQ") == true)

        val direct = MediaLinkEngine.inspectLink("https://cdn.example.org/files/sample.mp4").getOrThrow()
        assertEquals(MediaPlatform.DIRECT_FILE, direct.platform)
        assertTrue(direct.platform.isDirectCapable)

        assertTrue(MediaLinkEngine.ytDlpPresets.size >= 10)
        val cmd = MediaLinkEngine.ytDlpPresets.first { it.id == "audio_mp3" }.command(yt.normalizedUrl)
        assertTrue(cmd.contains("yt-dlp") && cmd.contains("--audio-format mp3"))
    }

    @Test
    fun `music beat tone collage and placeholder generators work`() {
        MusicAndStudioEngines.BeatGenre.entries.forEach { genre ->
            val track = MusicAndStudioEngines.generateBeatTrack(genre, genre.defaultBpm, bars = 4, seed = 3L, sampleRate = 8000)
            assertTrue("Beat ${genre.name} should produce audio", track.durationSec > 3f)
        }

        val tone = MusicAndStudioEngines.generateToneTrack(165f, MusicAndStudioEngines.WaveType.SINE, durationSec = 2f, sampleRate = 8000)
        assertEquals(2f, tone.durationSec, 0.05f)

        val rain = MusicAndStudioEngines.generateToneTrack(440f, MusicAndStudioEngines.WaveType.PINK_NOISE, durationSec = 2f, sampleRate = 8000)
        assertEquals(2f, rain.durationSec, 0.05f)

        val p1 = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888)
        p1.eraseColor(android.graphics.Color.RED)
        val p2 = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888)
        p2.eraseColor(android.graphics.Color.BLUE)
        val collage = MusicAndStudioEngines.renderCollage(
            listOf(p1, p2),
            MusicAndStudioEngines.CollageLayout.SIDE_BY_SIDE,
            gapPx = 8,
            bgColor = android.graphics.Color.WHITE,
            outputSize = 200
        )
        assertEquals(200, collage.width)
        assertEquals(200, collage.height)

        val ph = MusicAndStudioEngines.renderPlaceholderBitmap(320, 200, "#182235", "#2DD4BF", "Demo")
        assertEquals(320, ph.width)
        assertEquals(200, ph.height)
    }

    @Test
    fun `every single tool in catalog has a live route in ToolRouter and valid metadata`() {
        val routerFile = java.io.File("src/main/java/com/example/ui/ToolRouter.kt")
        assertTrue("ToolRouter.kt should exist for parity verification", routerFile.exists())
        val routerSource = routerFile.readText()

        ToolCatalog.allTools.forEach { tool ->
            assertTrue("Blank name on ${tool.id}", tool.name.isNotBlank())
            assertTrue("Blank description on ${tool.id}", tool.description.isNotBlank())
            assertTrue("Missing keywords on ${tool.id}", tool.keywords.isNotEmpty())
            assertTrue(
                "Tool '${tool.id}' has no matching route in ToolRouter.kt!",
                routerSource.contains("\"${tool.id}\" ->")
            )
        }
    }

    @Test
    fun `edge case safety across audio, media, ocr, and creator engines`() {
        // AudioDspEngine with empty & extreme parameters must never throw or output NaN/Inf
        val emptyTrack = com.example.tools.AudioTrackData("Empty", 8000, FloatArray(0))
        assertEquals(0f to 0f, AudioDspEngine.findBestWindow(emptyTrack.samples, 8000, 30f))
        assertEquals(32, AudioDspEngine.computeWaveformPeaks(emptyTrack.samples, 32).size)

        val tinyTrack = com.example.tools.AudioTrackData("Tiny", 8000, FloatArray(400) { 0.2f })
        val extremeMix = AudioDspEngine.processAudio(
            tinyTrack,
            AudioEditParams(
                startSec = 0f, endSec = 5f, speed = 0.5f, bassDb = 12f, trebleDb = -10f,
                reverbWet = 0.75f, delayWet = 0.55f, drive = 0.6f, lowPassHz = 4000f,
                spatial8D = true, reverse = true, fadeInSec = 10f, fadeOutSec = 10f, normalize = true
            )
        )
        assertTrue(extremeMix.left.all { !it.isNaN() && !it.isInfinite() })
        assertTrue(extremeMix.right.all { !it.isNaN() && !it.isInfinite() })

        // Extreme beat BPM / bars & extreme tone frequencies
        val fastBeat = MusicAndStudioEngines.generateBeatTrack(MusicAndStudioEngines.BeatGenre.TRAP, 999, 99, 1L, 8000)
        assertTrue(fastBeat.durationSec > 10f)
        val highTone = MusicAndStudioEngines.generateToneTrack(99999f, MusicAndStudioEngines.WaveType.SQUARE, 0.2f, 8000)
        assertTrue(highTone.samples.isNotEmpty())
        val emptyCollage = MusicAndStudioEngines.renderCollage(emptyList(), MusicAndStudioEngines.CollageLayout.GRID_4, 12, android.graphics.Color.BLACK, 128)
        assertEquals(128, emptyCollage.width)

        // MediaLinkEngine malformed & empty inputs fail cleanly without crashing
        assertTrue(MediaLinkEngine.inspectLink("").isFailure)
        assertTrue(MediaLinkEngine.inspectLink("https://cdn.test.org/track.mp3").getOrThrow().platform.isDirectCapable)
        assertTrue(MediaLinkEngine.inspectLink("https://cdn.test.org/clip.webm").getOrThrow().platform.isDirectCapable)
        assertTrue(MediaLinkEngine.formatBytes(512).contains("B"))
        assertTrue(MediaLinkEngine.formatBytes(2_500_000).contains("MB"))

        // PhotoTextEditorEngine empty region list returns untouched copy
        val bmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.GREEN)
        val untouched = PhotoTextEditorEngine.renderEditedBitmap(bmp, emptyList())
        assertEquals(android.graphics.Color.GREEN, untouched.getPixel(32, 32))

        // CreatorLabEngines blank inputs produce useful defaults
        assertEquals(12, CreatorLabEngines.generateUsernames("   ", "Aesthetic", false, false, 1L).size)
        assertTrue(CreatorLabEngines.buildVideoScript("", "Tutorial").fullScript.isNotBlank())
        assertFalse(CreatorLabEngines.parseAndValidateChapters("").valid)
    }

    @Test
    fun `wallpaper factory, mesh gradients, patterns, filters, and hub parsers`() {
        assertEquals(9, WallpaperStyle.entries.size)
        assertEquals(27, WallpaperEngine.meshPresets.size)
        assertEquals(8, PatternStyle.entries.size)
        assertTrue(WallpaperEngine.curatedPalettes.size >= 10)

        val pal = WallpaperEngine.generateRandomPalette(12345L)
        assertEquals(5, pal.colors.size)

        // All 9 procedural engines render clean non-empty bitmaps without throwing
        WallpaperStyle.entries.forEach { st ->
            val bmp = WallpaperEngine.renderProceduralWallpaper(st, pal, 160, 280, seed = 7L, grain = 0.08f, glow = 0.7f, amoledDark = false)
            assertEquals(160, bmp.width)
            assertEquals(280, bmp.height)
            bmp.recycle()
        }

        // Mesh gradient presets render smoothly
        val mesh = WallpaperEngine.renderMeshGradient(WallpaperEngine.meshPresets.last(), 160, 280, phase = 0.35f)
        assertEquals(160, mesh.width)
        assertEquals(280, mesh.height)

        // All 8 geometric pattern engines render cleanly
        PatternStyle.entries.forEach { ps ->
            val pb = WallpaperEngine.renderPatternWallpaper(ps, pal, 160, 280, density = 0.5f, strokeScale = 0.4f, angleDeg = 15f, grain = 0.05f, amoledDark = true)
            assertEquals(160, pb.width)
            assertEquals(280, pb.height)
            pb.recycle()
        }

        // Filter overlay pipeline runs safely
        val filtered = WallpaperEngine.applyWallpaperFilters(
            mesh,
            WallpaperFilterParams(blurStrength = 0.5f, brightness = -0.1f, saturation = 1.2f, amoledDim = 0.3f)
        )
        assertEquals(160, filtered.width)
        assertEquals(280, filtered.height)
        mesh.recycle()
        filtered.recycle()

        // Bing Daily JSON parser
        val bingItems = WallpaperHubClient.parseBingJson(
            """{"images":[{"startdate":"20261229","urlbase":"/th?id=OHR.Test","title":"Alpine Dawn","copyright":"Alpine Dawn (© Photo)"}]}"""
        )
        assertEquals(1, bingItems.size)
        assertTrue(bingItems[0].fullUrl.endsWith("_UHD.jpg"))
        assertEquals("Alpine Dawn", bingItems[0].title)

        // Wallhaven JSON parser
        val whItems = WallpaperHubClient.parseWallhavenJson(
            """{"data":[{"id":"abc123","category":"general","resolution":"1080x1920","file_type":"image/png","path":"https://w.wallhaven.cc/full/ab/wallhaven-abc123.png","thumbs":{"large":"https://th.wallhaven.cc/lg/ab/abc123.jpg"}}]}"""
        )
        assertEquals(1, whItems.size)
        assertEquals("wh_abc123", whItems[0].id)
        assertEquals("1080x1920", whItems[0].resolution)
    }

    @Test
    fun `open media archive client parses search and downloadable files`() {
        val searchJson = """
            {"response":{"docs":[{"identifier":"nasa_moon","title":"Apollo Footage","creator":["NASA"],"downloads":12345}]}}
        """.trimIndent()
        val items = OpenMediaArchiveClient.parseSearchJson(searchJson, ArchiveMediaType.VIDEO)
        assertEquals(1, items.size)
        assertEquals("nasa_moon", items[0].identifier)
        assertEquals("NASA", items[0].creator)

        val metaJson = """
            {"files":[
                {"name":"moon_thumb.mp4","size":"1000"},
                {"name":"moon clip.mp4","size":"5242880"},
                {"name":"moon_notes.txt","size":"120"}
            ]}
        """.trimIndent()
        val files = OpenMediaArchiveClient.parseMetadataJson("nasa_moon", metaJson, ArchiveMediaType.VIDEO)
        assertEquals(1, files.size)
        assertEquals("MP4", files[0].format)
        assertTrue(files[0].downloadUrl.contains("moon%20clip.mp4"))

        // MediaEngine & LocalVideoAudioExtractor helpers
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = DirectUrlMediaEngine(context)
        assertEquals("nasa_moon", engine.extractArchiveIdentifier("https://archive.org/details/nasa_moon"))
        assertEquals("1:05", DirectUrlMediaEngine.formatDuration(65L))
        assertEquals("0:30", LocalVideoAudioExtractor.formatSec(30f))
        assertEquals("2:15", LocalVideoAudioExtractor.formatSec(135f))
    }
}
