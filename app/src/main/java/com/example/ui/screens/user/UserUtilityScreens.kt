package com.example.ui.screens.user

import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.example.Config
import com.example.R
import com.example.data.model.InboxMessageDto
import com.example.ui.components.*
import com.example.ui.theme.PremiumGold
import com.example.ui.theme.WaGreen
import com.example.ui.viewmodel.MainUiState
import com.example.util.*

@Composable
fun MyLimitScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    LaunchedEffect(Unit) { onRefresh() }
    val limit = state.limitInfo

    Scaffold(
        topBar = { WaTopBar(title = uiStr(R.string.btn_my_limit), showBack = true, onBackClick = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val premium = limit?.premium ?: state.me?.premium
                if (premium?.active == true) {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = PremiumGold.copy(alpha = 0.14f)),
                        border = BorderStroke(1.dp, PremiumGold.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StyledText(
                                text = uiStr(R.string.premium_member_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = PremiumGold
                            )
                            premium.expiresAt?.let {
                                StyledText(text = uiStr(R.string.expires_on, it))
                            }
                            premium.dailyLimit?.let {
                                StyledText(text = uiText("%s: %d", uiStr(R.string.daily_limit), it))
                            }
                        }
                    }
                }

                Card(shape = MaterialTheme.shapes.extraLarge) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        StyledText(
                            text = uiStr(R.string.your_daily_limit_status),
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (limit == null) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        } else if (limit.unlimited) {
                            StyledText(
                                text = uiStr(R.string.unlimited),
                                style = MaterialTheme.typography.headlineSmall,
                                color = WaGreen
                            )
                        } else {
                            LimitRow(uiStr(R.string.todays_limit), limit.limit.toString())
                            LimitRow(uiStr(R.string.checked), limit.used.toString())
                            LimitRow(uiStr(R.string.remaining), limit.remaining.toString())
                            val progress = if (limit.limit > 0) (limit.used.toFloat() / limit.limit).coerceIn(0f, 1f) else 0f
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                color = WaGreen
                            )
                            StyledText(
                                text = uiStr(R.string.limit_resets_midnight),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (limit.remaining <= 0) {
                                HorizontalDivider()
                                ErrorBannerCard(message = uiStr(R.string.daily_limit_exhausted))
                                AdminContactButtons()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LimitRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        StyledText(text = label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun DownloadResultsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenCloudSync: () -> Unit = {}
) {
    LaunchedEffect(Unit) { onRefresh() }
    val context = LocalContext.current
    val last = state.lastResult
    val shareTitle = uiStr(R.string.share)

    Scaffold(
        topBar = { WaTopBar(title = uiStr(R.string.btn_download_results), showBack = true, onBackClick = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (last == null || (last.hasWa.isEmpty() && last.noWa.isEmpty() && last.checkedAt.isNullOrBlank())) {
                    EmptyStateCard(
                        icon = Icons.Default.Download,
                        message = uiStr(R.string.no_check_results_yet)
                    )
                } else {
                    Card(shape = MaterialTheme.shapes.extraLarge) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StyledText(
                                text = uiStr(R.string.last_check_time, last.checkedAt ?: "-"),
                                style = MaterialTheme.typography.titleMedium
                            )
                            LimitRow(uiStr(R.string.has_whatsapp), last.hasWa.size.toString())
                            LimitRow(uiStr(R.string.no_whatsapp), last.noWa.size.toString())

                            HorizontalDivider()

                            Button(
                                onClick = {
                                    val name = "has_whatsapp_${FileHelper.timestampTag()}.txt"
                                    val bytes = PhoneNumberParser.formatForExport(last.hasWa).toByteArray()
                                    FileHelper.saveToDownloads(context, name, "text/plain", bytes)
                                        .onSuccess { Toast.makeText(context, name, Toast.LENGTH_LONG).show() }
                                },
                                enabled = last.hasWa.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_has_wa_btn")
                            ) {
                                StyledText(text = uiStr(R.string.save_has_wa))
                            }
                            OutlinedButton(
                                onClick = {
                                    val name = "has_whatsapp_${FileHelper.timestampTag()}.txt"
                                    val bytes = PhoneNumberParser.formatForExport(last.hasWa).toByteArray()
                                    FileHelper.shareBytesAsFile(context, name, "text/plain", bytes, shareTitle)
                                },
                                enabled = last.hasWa.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("share_has_wa_btn")
                            ) {
                                StyledText(text = uiStr(R.string.share_has_wa))
                            }

                            Button(
                                onClick = {
                                    val name = "no_whatsapp_${FileHelper.timestampTag()}.txt"
                                    val bytes = PhoneNumberParser.formatForExport(last.noWa).toByteArray()
                                    FileHelper.saveToDownloads(context, name, "text/plain", bytes)
                                        .onSuccess { Toast.makeText(context, name, Toast.LENGTH_LONG).show() }
                                },
                                enabled = last.noWa.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_no_wa_btn")
                            ) {
                                StyledText(text = uiStr(R.string.save_no_wa))
                            }
                            OutlinedButton(
                                onClick = {
                                    val name = "no_whatsapp_${FileHelper.timestampTag()}.txt"
                                    val bytes = PhoneNumberParser.formatForExport(last.noWa).toByteArray()
                                    FileHelper.shareBytesAsFile(context, name, "text/plain", bytes, shareTitle)
                                },
                                enabled = last.noWa.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("share_no_wa_btn")
                            ) {
                                StyledText(text = uiStr(R.string.share_no_wa))
                            }

                            HorizontalDivider()

                            OutlinedButton(
                                onClick = onOpenCloudSync,
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_firebase_sync_from_results_btn")
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                StyledText(text = uiStr(R.string.firebase_save_last_check_btn))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HowToUseScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = { WaTopBar(title = uiStr(R.string.btn_how_to_use), showBack = true, onBackClick = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GuideStepCard(uiStr(R.string.how_step_1_title), uiStr(R.string.how_step_1_body))
                GuideStepCard(uiStr(R.string.how_step_2_title), uiStr(R.string.how_step_2_body))
                GuideStepCard(uiStr(R.string.how_country_code_title), uiStr(R.string.how_country_code_body))
                GuideStepCard(uiStr(R.string.how_limit_files_title), uiStr(R.string.how_limit_files_body))
            }
        }
    }
}

@Composable
private fun GuideStepCard(title: String, body: String) {
    Card(shape = MaterialTheme.shapes.large) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StyledText(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            StyledText(text = body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun AllNumberFileScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Scaffold(
        topBar = { WaTopBar(title = uiStr(R.string.btn_all_number_file), showBack = true, onBackClick = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderShared,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = WaGreen
                    )
                    StyledText(
                        text = uiStr(R.string.get_numbers_official_channel),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = Config.OFFICIAL_CHANNEL_URL,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Button(
                        onClick = { FileHelper.openExternalUrl(context, Config.OFFICIAL_CHANNEL_URL) },
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("open_official_channel_btn"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(containerColor = WaGreen, contentColor = Color(0xFF03210E))
                    ) {
                        StyledText(text = uiStr(R.string.open_telegram_channel))
                    }
                }
            }
        }
    }
}

@Composable
fun InboxScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onMarkRead: (String) -> Unit
) {
    LaunchedEffect(Unit) { onRefresh() }
    val context = LocalContext.current
    val localeState = LocalAppLocale.current
    val gifImageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory())
                else add(GifDecoder.Factory())
            }
            .build()
    }

    Scaffold(
        topBar = { WaTopBar(title = uiStr(R.string.btn_inbox), showBack = true, onBackClick = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        if (state.inboxLoading && state.inbox.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (state.inbox.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(16.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(icon = Icons.Default.Inbox, message = uiStr(R.string.inbox_empty))
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(state.inbox, key = { it.id }) { msg ->
                    LaunchedEffect(msg.id) {
                        if (!msg.read) onMarkRead(msg.id)
                    }
                    InboxItemCard(
                        msg = msg,
                        localeState = localeState,
                        imageLoader = gifImageLoader
                    )
                }
            }
        }
    }
}

@Composable
private fun InboxItemCard(
    msg: InboxMessageDto,
    localeState: AppLocaleState,
    imageLoader: ImageLoader
) {
    val context = LocalContext.current
    val localizedCtx = localeState.localizedContext ?: context
    val (title, body) = remember(msg, localeState.language) {
        SystemMessageFormatter.formatInboxMessage(localizedCtx, localeState, msg)
    }
    val resolvedMedia = remember(msg.mediaUrl) { Config.resolveMediaUrl(msg.mediaUrl) }
    val isSystemFormatted = msg.type in setOf(
        "premium_granted", "premium_removed", "premium_expired", "premium_expired_admin", "scheduled_broadcast_done"
    )

    Card(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = if (!msg.read) BorderStroke(1.5.dp, WaGreen) else null
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StyledText(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                msg.createdAt?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (body.isNotBlank()) {
                if (isSystemFormatted) {
                    StyledText(text = body, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text(text = body, style = MaterialTheme.typography.bodyMedium)
                }
            }

            if (msg.type == "premium_expired") {
                AdminContactButtons()
            }

            if (!resolvedMedia.isNullOrBlank()) {
                val lowerUrl = resolvedMedia.lowercase()
                val mType = msg.mediaType?.lowercase().orEmpty()
                when {
                    mType.contains("video") || lowerUrl.endsWith(".mp4") || lowerUrl.endsWith(".webm") -> {
                        InboxVideoPlayer(url = resolvedMedia)
                    }
                    mType.contains("audio") || lowerUrl.endsWith(".mp3") || lowerUrl.endsWith(".ogg") || lowerUrl.endsWith(".m4a") || lowerUrl.endsWith(".wav") -> {
                        InboxAudioPlayer(url = resolvedMedia)
                    }
                    else -> {
                        AsyncImage(
                            model = resolvedMedia,
                            imageLoader = imageLoader,
                            contentDescription = "Inbox attachment",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .clip(MaterialTheme.shapes.medium)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InboxAudioPlayer(url: String) {
    var isPlaying by remember { mutableStateOf(false) }
    val player = remember(url) { MediaPlayer() }
    var prepared by remember { mutableStateOf(false) }

    DisposableEffect(url) {
        runCatching {
            player.setDataSource(url)
            player.setOnPreparedListener { prepared = true }
            player.setOnCompletionListener { isPlaying = false }
            player.prepareAsync()
        }
        onDispose {
            runCatching { player.release() }
        }
    }

    OutlinedButton(
        onClick = {
            if (!prepared) return@OutlinedButton
            if (isPlaying) {
                player.pause()
                isPlaying = false
            } else {
                player.start()
                isPlaying = true
            }
        },
        modifier = Modifier.fillMaxWidth().height(48.dp)
    ) {
        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        StyledText(text = uiStr(if (isPlaying) R.string.pause_audio else R.string.play_audio))
    }
}

@Composable
private fun InboxVideoPlayer(url: String) {
    var showPlayer by remember { mutableStateOf(false) }
    if (!showPlayer) {
        OutlinedButton(
            onClick = { showPlayer = true },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Default.PlayCircle, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            StyledText(text = uiStr(R.string.play_video))
        }
    } else {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    val controller = MediaController(ctx)
                    controller.setAnchorView(this)
                    setMediaController(controller)
                    setVideoURI(Uri.parse(url))
                    setOnPreparedListener { start() }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(MaterialTheme.shapes.medium)
        )
    }
}

@Composable
fun SettingsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSetLanguage: (String) -> Unit,
    onSetThemeMode: (String) -> Unit,
    onOpenCloudSync: () -> Unit = {},
    onLogout: () -> Unit
) {
    var showLogoutConfirm by remember { mutableStateOf(false) }

    if (showLogoutConfirm) {
        ConfirmDialog(
            title = uiStr(R.string.logout),
            message = uiStr(R.string.logout_confirm),
            isDestructive = true,
            onConfirm = {
                showLogoutConfirm = false
                onLogout()
            },
            onDismiss = { showLogoutConfirm = false }
        )
    }

    Scaffold(
        topBar = { WaTopBar(title = uiStr(R.string.settings), showBack = true, onBackClick = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Language Card
                Card(shape = MaterialTheme.shapes.large) {
                    Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StyledText(text = uiStr(R.string.language), style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(
                                selected = state.language == "en",
                                onClick = { onSetLanguage("en") },
                                label = { StyledText(uiStr(R.string.english)) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("lang_en_chip")
                            )
                            FilterChip(
                                selected = state.language == "bn",
                                onClick = { onSetLanguage("bn") },
                                label = { Text("বাংলা") },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("lang_bn_chip")
                            )
                        }
                    }
                }

                // Theme Card
                Card(shape = MaterialTheme.shapes.large) {
                    Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StyledText(text = uiStr(R.string.theme_mode), style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = state.themeMode == "system",
                                onClick = { onSetThemeMode("system") },
                                label = { StyledText(uiStr(R.string.theme_system), maxLines = 1) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("theme_system_chip")
                            )
                            FilterChip(
                                selected = state.themeMode == "light",
                                onClick = { onSetThemeMode("light") },
                                label = { StyledText(uiStr(R.string.theme_light), maxLines = 1) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("theme_light_chip")
                            )
                            FilterChip(
                                selected = state.themeMode == "dark",
                                onClick = { onSetThemeMode("dark") },
                                label = { StyledText(uiStr(R.string.theme_dark), maxLines = 1) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("theme_dark_chip")
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onOpenCloudSync,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("settings_firebase_sync_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Default.CloudSync, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    StyledText(text = uiStr(R.string.firebase_open_cloud_sync))
                }

                Button(
                    onClick = { showLogoutConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("settings_logout_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Default.Logout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    StyledText(text = uiStr(R.string.logout))
                }
            }
        }
    }
}
