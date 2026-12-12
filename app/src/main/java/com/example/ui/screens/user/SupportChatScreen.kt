package com.example.ui.screens.user

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.SupportMessageDto
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.StyledText
import com.example.ui.components.WaTopBar
import com.example.ui.theme.WaGreen
import com.example.ui.viewmodel.MainUiState
import com.example.util.uiStr

@Composable
fun SupportChatScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onLoad: () -> Unit,
    onSend: (String) -> Unit,
    onDownloadFile: (String, String) -> Unit = { _, _ -> }
) {
    LaunchedEffect(Unit) { onLoad() }

    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(state.supportMessages.size) {
        if (state.supportMessages.isNotEmpty()) {
            listState.animateScrollToItem(state.supportMessages.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            WaTopBar(
                title = uiStr(R.string.support_chat_title),
                showBack = true,
                onBackClick = onBack,
                extraActions = {
                    IconButton(onClick = onLoad) {
                        Icon(Icons.Default.Refresh, contentDescription = uiStr(R.string.retry))
                    }
                }
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                StyledText(
                    text = uiStr(R.string.support_text_only_note),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            state.supportError?.let { err ->
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    ErrorBannerCard(message = err, onRetry = onLoad)
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (state.supportLoading && state.supportMessages.isEmpty()) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                } else if (state.supportMessages.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Default.ChatBubbleOutline,
                        message = uiStr(R.string.support_empty_hint),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                            .widthIn(max = 480.dp)
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.supportMessages, key = { it.id }) { msg ->
                            SupportMessageBubble(
                                msg = msg,
                                isMine = msg.senderRole == "user",
                                senderLabel = if (msg.senderRole == "user") {
                                    uiStr(R.string.support_you_label)
                                } else {
                                    uiStr(R.string.support_admin_label)
                                },
                                onDownloadFile = onDownloadFile
                            )
                        }
                    }
                }
            }

            // Text-only composer (no attachments/media)
            Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { StyledText(uiStr(R.string.support_input_hint)) },
                        maxLines = 4,
                        modifier = Modifier.weight(1f).testTag("support_message_input")
                    )
                    FilledIconButton(
                        onClick = {
                            val textToSend = input.trim()
                            if (textToSend.isNotEmpty()) {
                                onSend(textToSend)
                                input = ""
                            }
                        },
                        enabled = input.isNotBlank() && !state.supportSending,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = WaGreen,
                            contentColor = Color(0xFF03210E)
                        ),
                        modifier = Modifier.size(48.dp).testTag("support_send_button")
                    ) {
                        if (state.supportSending) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = uiStr(R.string.submit)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SupportMessageBubble(
    msg: SupportMessageDto,
    isMine: Boolean,
    senderLabel: String,
    onDownloadFile: (String, String) -> Unit = { _, _ -> }
) {
    val contentColor = if (isMine) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isMine) 16.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 16.dp
            ),
            color = if (isMine) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StyledText(
                    text = senderLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (msg.text.isNotBlank()) {
                    Text(
                        text = msg.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor
                    )
                }
                if (!msg.fileUrl.isNullOrBlank()) {
                    val fName = msg.fileName?.takeIf { it.isNotBlank() } ?: "file.txt"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = fName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedButton(
                                onClick = { onDownloadFile(msg.fileUrl, fName) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                StyledText(text = uiStr(R.string.download_txt_file), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                if (!msg.createdAt.isNullOrBlank()) {
                    Text(
                        text = msg.createdAt,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        }
    }
}
