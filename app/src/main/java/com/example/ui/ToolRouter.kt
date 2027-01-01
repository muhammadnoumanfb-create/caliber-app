package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tools.ToolDefinition
import com.example.ui.tools.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolDetailScreen(
    tool: ToolDefinition,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSaveSnippet: (String, String) -> Unit,
    snackbarHostState: SnackbarHostState,
    onNotifySaved: (String) -> Unit,
    sharedMediaUrl: String? = null,
    onConsumeSharedUrl: () -> Unit = {},
    initialFrameVideoUri: String? = null,
    onConsumeFrameVideoUri: () -> Unit = {},
    onOpenFrameGrabberWithUri: (String) -> Unit = {},
) {
    BackHandler(onBack = onBack)

    val saveWithToast: (String, String) -> Unit = { title, content ->
        onSaveSnippet(title, content)
        onNotifySaved(title)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("tool_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to tools")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = tool.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = tool.category.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tool.category.accent
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.testTag("favorite_toggle_button")) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = if (isFavorite) "Remove favorite" else "Add to favorites",
                            tint = if (isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .align(Alignment.CenterHorizontally)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = tool.category.accent.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, tool.category.accent.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(tool.category.accent.copy(alpha = 0.18f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(tool.icon, contentDescription = null, tint = tool.category.accent, modifier = Modifier.size(22.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tool.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.OfflinePin, null, tint = tool.category.accent, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = when (tool.id) {
                                        "wallpaper_hub" -> "Keyless Public Feeds + Offline Filters"
                                        "media_link_studio" -> "Direct Media Downloader"
                                        else -> "100% On-Device Offline"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tool.category.accent
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .align(Alignment.CenterHorizontally)
            ) {
                RenderToolById(
                    tool.id,
                    saveWithToast,
                    sharedMediaUrl,
                    onConsumeSharedUrl,
                    initialFrameVideoUri,
                    onConsumeFrameVideoUri,
                    onOpenFrameGrabberWithUri
                )
            }

            Spacer(Modifier.height(36.dp))
        }
    }
}

@Composable
private fun RenderToolById(
    toolId: String,
    onSave: (String, String) -> Unit,
    sharedMediaUrl: String? = null,
    onConsumeSharedUrl: () -> Unit = {},
    initialFrameVideoUri: String? = null,
    onConsumeFrameVideoUri: () -> Unit = {},
    onOpenFrameGrabberWithUri: (String) -> Unit = {},
) {
    when (toolId) {
        // Creator Studio
        "photo_enhancer" -> PhotoEnhancerScreen()
        "photo_text_editor" -> PhotoTextEditorScreen(onSave)
        "vibe_ringtone_studio" -> VibeRingtoneStudioScreen()
        "waveform_audio_lab" -> WaveformAudioLabScreen()
        "media_link_studio" -> MediaLinkStudioScreen(sharedMediaUrl, onConsumeSharedUrl, onSave, onOpenFrameGrabber = onOpenFrameGrabberWithUri)
        "video_audio_extractor" -> VideoAudioExtractorScreen()
        "video_frame_grabber" -> VideoFrameGrabberScreen(initialFrameVideoUri, onConsumeFrameVideoUri)
        "video_compressor" -> VideoCompressorScreen()
        "video_speed_loop_lab" -> VideoSpeedLoopLabScreen()
        "lossless_audio_fx_studio" -> LosslessAudioFxStudioScreen()
        "photo_metadata_inspector" -> PhotoMetadataInspectorScreen()
        "storage_cleaner" -> StorageCleanerScreen()
        "auto_captions_studio" -> AutoCaptionsStudioScreen()
        "document_scanner" -> DocumentScannerScreen()
        "photo_privacy_blur" -> PhotoPrivacyBlurScreen()
        "clip_joiner_watermark" -> ClipJoinerWatermarkScreen()
        "looper_beat_pad" -> BeatMakerScreen()
        "voice_memo_studio" -> VoiceMemoStudioScreen()
        "pdf_card_maker" -> PdfStudioScreen()
        "collage_maker" -> PhotoCollageScreen()
        "wallpaper_factory" -> WallpaperFactoryScreen()
        "mesh_gradient_studio" -> MeshGradientStudioScreen()
        "pattern_wallpaper_lab" -> PatternWallpaperScreen()
        "wallpaper_hub" -> WallpaperHubScreen()
        "tone_frequency_lab" -> ToneFrequencyLabScreen()
        "image_compressor" -> ImageCompressorScreen()
        "palette_filter_lab" -> PaletteFilterLabScreen()
        "teleprompter" -> TeleprompterScreen()
        "safe_zone_guide" -> SafeZoneAndBitrateScreen()
        "title_hashtag_studio" -> TitleHashtagStudioScreen(onSave)
        "bpm_timecode_studio" -> BpmTimecodeStudioScreen()
        "focus_pomodoro" -> FocusPomodoroScreen()
        "brand_palette_studio" -> BrandPaletteStudioScreen()
        "username_generator" -> UsernameGeneratorScreen(onSave)
        "video_script_builder" -> VideoScriptBuilderScreen(onSave)
        "thumbnail_lab" -> ThumbnailLabScreen()
        "caption_hashtag_lab" -> CaptionHashtagLabScreen(onSave)
        "chapter_maker" -> ChapterMakerScreen(onSave)
        "vcard_qr_studio" -> VcardQrStudioScreen(onSave)
        "device_diagnostics" -> HardwareDiagnosticsScreen()
        // Everyday & Fun
        "emoji_generator" -> EmojiGeneratorScreen(onSave)
        "fancy_fonts_studio" -> FancyFontsStudioScreen(onSave)
        "symbol_bio_builder" -> BioSymbolsScreen()
        "coin_dice_oracle" -> DiceCoinOracleScreen()
        "challenge_generator" -> ChallengeGeneratorScreen(onSave)
        "decision_wheel" -> DecisionWheelScreen()
        "bill_splitter" -> BillSplitterScreen()
        "daily_reminder_studio" -> DailyReminderStudioScreen()
        // Privacy & Ad-Shield
        "email_alias_tool" -> EmailAliasToolScreen(onSave)
        "clean_link_stripper" -> CleanLinkStripperScreen(onSave)
        "dns_hosts_shield" -> DnsHostsShieldScreen(onSave)
        // Crypto
        "token_generator" -> TokenGeneratorScreen(onSave)
        "hash_text" -> HashTextScreen(onSave)
        "password_hash" -> PasswordHashScreen(onSave)
        "uuid_generator" -> UuidGeneratorScreen(onSave)
        "encrypt_decrypt" -> EncryptDecryptScreen(onSave)
        "rsa_key_pair" -> RsaKeyPairScreen(onSave)
        "password_strength" -> PasswordStrengthScreen()
        // Converter
        "date_time_converter" -> DateTimeConverterScreen(onSave)
        "integer_base_converter" -> BaseConverterScreen()
        "roman_numeral_converter" -> RomanNumeralScreen()
        "base64_string" -> Base64StringScreen(onSave)
        "color_converter" -> ColorConverterScreen()
        "case_converter" -> CaseConverterScreen()
        "text_to_binary" -> TextToBinaryScreen(onSave)
        "json_yaml_toml" -> JsonYamlTomlScreen(onSave)
        "list_converter" -> ListConverterScreen(onSave)
        // Web
        "url_encoder" -> UrlEncoderScreen(onSave)
        "html_entities" -> HtmlEntitiesScreen(onSave)
        "url_parser" -> UrlParserScreen()
        "jwt_parser" -> JwtParserScreen(onSave)
        "otp_code_generator" -> TotpGeneratorScreen()
        "http_status_codes" -> HttpStatusCodesScreen()
        "user_agent_parser" -> UserAgentParserScreen()
        "mime_types" -> MimeTypesScreen()
        "meta_tag_generator" -> MetaTagGeneratorScreen(onSave)
        // Media / Codes
        "qr_code_generator" -> QrCodeGeneratorScreen()
        "wifi_qr_generator" -> WifiQrGeneratorScreen(onSave)
        "svg_placeholder" -> SvgPlaceholderScreen(onSave)
        "contrast_checker" -> ContrastCheckerScreen()
        // Development
        "json_formatter" -> JsonFormatterScreen(onSave)
        "json_diff" -> JsonDiffScreen(onSave)
        "sql_formatter" -> SqlFormatterScreen(onSave)
        "crontab_generator" -> CrontabGeneratorScreen(onSave)
        "regex_tester" -> RegexTesterScreen()
        "chmod_calculator" -> ChmodCalculatorScreen()
        "docker_run_compose" -> DockerRunComposeScreen(onSave)
        "git_cheatsheet" -> GitCheatsheetScreen()
        "keycode_info" -> KeycodeInfoScreen()
        // Network
        "ipv4_subnet_calculator" -> Ipv4SubnetScreen()
        "ipv4_address_converter" -> Ipv4ConverterScreen()
        "mac_address_generator" -> MacGeneratorScreen(onSave)
        "mac_address_lookup" -> MacLookupScreen()
        // Math
        "math_evaluator" -> MathEvaluatorScreen()
        "eta_calculator" -> EtaCalculatorScreen()
        "percentage_calculator" -> PercentageCalculatorScreen()
        "benchmark_builder" -> BenchmarkBuilderScreen()
        // Measurement
        "chronometer" -> ChronometerScreen()
        "temperature_converter" -> TemperatureConverterScreen()
        "unit_converter" -> UnitConverterScreen()
        "bandwidth_converter" -> BandwidthConverterScreen()
        // Text
        "lorem_ipsum" -> LoremIpsumScreen(onSave)
        "text_statistics" -> TextStatisticsScreen()
        "string_obfuscator" -> StringObfuscatorScreen(onSave)
        "text_diff" -> TextDiffScreen()
        "slug_generator" -> SlugGeneratorScreen()
        // Data
        "random_address_gen" -> RandomAddressScreen(onSave)
        "phone_parser" -> PhoneParserScreen()
        "iban_validator" -> IbanValidatorScreen()
        "random_port_generator" -> RandomPortGeneratorScreen()
    }
}
