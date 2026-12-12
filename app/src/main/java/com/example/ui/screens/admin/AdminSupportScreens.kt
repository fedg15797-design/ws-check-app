package com.example.ui.screens.admin

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.StatusPill
import com.example.ui.components.StyledText
import com.example.ui.components.WaTopBar
import com.example.ui.screens.user.SupportMessageBubble
import com.example.ui.theme.WaGreen
import com.example.ui.viewmodel.AdminUiState
import com.example.util.FileHelper
import com.example.util.uiStr

@Composable
fun AdminSupportListScreen(
    state: AdminUiState,
    onLoadThreads: () -> Unit,
    onOpenUserChat: (String) -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoadThreads() }

    var directUserId by remember { mutableStateOf("") }

    AdminScaffold(uiStr(R.string.nav_support_chat), onOpenDrawer, onBackToHome) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Card(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StyledText(
                                text = uiStr(R.string.support_text_only_note),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onLoadThreads) {
                                Icon(Icons.Default.Refresh, contentDescription = uiStr(R.string.retry))
                            }
                        }

                        state.error?.let { ErrorBannerCard(it) }

                        OutlinedTextField(
                            value = directUserId,
                            onValueChange = { directUserId = it },
                            label = { StyledText(uiStr(R.string.support_open_user_id_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("admin_support_user_id_input")
                        )

                        Button(
                            onClick = { onOpenUserChat(directUserId.trim()) },
                            enabled = directUserId.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("admin_support_open_chat_btn"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WaGreen,
                                contentColor = Color(0xFF03210E)
                            )
                        ) {
                            StyledText(uiStr(R.string.support_open_chat_btn))
                        }
                    }
                }
            }

            if (state.loading && state.supportThreads.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else if (state.supportThreads.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.ChatBubbleOutline,
                        message = uiStr(R.string.support_threads_empty),
                        modifier = Modifier.widthIn(max = 600.dp)
                    )
                }
            } else {
                items(state.supportThreads, key = { it.userId }) { thread ->
                    Card(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .clickable { onOpenUserChat(thread.userId) }
                            .testTag("support_thread_${thread.userId}"),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = thread.username,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "(${thread.userId})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = thread.lastMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!thread.lastMessageAt.isNullOrBlank()) {
                                    Text(
                                        text = thread.lastMessageAt,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (thread.unreadCount > 0) {
                                StatusPill(
                                    label = uiStr(R.string.support_unread_count, thread.unreadCount),
                                    color = WaGreen
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminSupportChatScreen(
    userId: String,
    state: AdminUiState,
    onLoadChat: (String) -> Unit,
    onSendReply: (String, String, Uri?, () -> Unit) -> Unit,
    onDownloadFile: (String, String) -> Unit = { _, _ -> },
    onBack: () -> Unit
) {
    LaunchedEffect(userId) { onLoadChat(userId) }

    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var selectedTxtUri by remember { mutableStateOf<Uri?>(null) }
    var selectedTxtName by remember { mutableStateOf<String?>(null) }
    val onlyTxtMsg = uiStr(R.string.only_txt_allowed)

    val txtPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = FileHelper.getFileName(context, uri)
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val isTxt = name.lowercase().endsWith(".txt") || mime.startsWith("text/plain")
            if (isTxt) {
                selectedTxtUri = uri
                selectedTxtName = name
            } else {
                Toast.makeText(context, onlyTxtMsg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val listState = rememberLazyListState()

    LaunchedEffect(state.activeSupportMessages.size) {
        if (state.activeSupportMessages.isNotEmpty()) {
            listState.animateScrollToItem(state.activeSupportMessages.lastIndex)
        }
    }

    val user = state.activeSupportUser
    val title = if (user != null) {
        uiStr(R.string.support_chat_with_user, user.username, user.id)
    } else {
        uiStr(R.string.support_chat_with_user, userId, userId)
    }

    Scaffold(
        topBar = {
            WaTopBar(
                title = title,
                showBack = true,
                onBackClick = onBack,
                extraActions = {
                    IconButton(onClick = { onLoadChat(userId) }) {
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
            state.error?.let { err ->
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    ErrorBannerCard(message = err, onRetry = { onLoadChat(userId) })
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (state.loading && state.activeSupportMessages.isEmpty()) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                } else if (state.activeSupportMessages.isEmpty()) {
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
                        items(state.activeSupportMessages, key = { it.id }) { msg ->
                            val isAdminMsg = msg.senderRole == "admin"
                            SupportMessageBubble(
                                msg = msg,
                                isMine = isAdminMsg,
                                senderLabel = if (isAdminMsg) {
                                    uiStr(R.string.support_admin_label)
                                } else {
                                    user?.username ?: msg.userId
                                },
                                onDownloadFile = onDownloadFile
                            )
                        }
                    }
                }
            }

            // Admin reply bar (text + .txt attachment)
            Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (selectedTxtUri != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, top = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = selectedTxtName ?: "file.txt",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        selectedTxtUri = null
                                        selectedTxtName = null
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = uiStr(R.string.cancel), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { txtPicker.launch(arrayOf("text/plain")) },
                            enabled = !state.supportSending,
                            modifier = Modifier.size(48.dp).testTag("admin_support_attach_txt_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AttachFile,
                                contentDescription = uiStr(R.string.attach_txt_file)
                            )
                        }
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            placeholder = { StyledText(uiStr(R.string.support_input_hint)) },
                            maxLines = 4,
                            modifier = Modifier.weight(1f).testTag("admin_support_reply_input")
                        )
                        FilledIconButton(
                            onClick = {
                                val textToSend = input.trim()
                                val uriToSend = selectedTxtUri
                                if (textToSend.isNotEmpty() || uriToSend != null) {
                                    onSendReply(userId, textToSend, uriToSend) {
                                        input = ""
                                        selectedTxtUri = null
                                        selectedTxtName = null
                                    }
                                }
                            },
                            enabled = (input.isNotBlank() || selectedTxtUri != null) && !state.supportSending,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = WaGreen,
                                contentColor = Color(0xFF03210E)
                            ),
                            modifier = Modifier.size(48.dp).testTag("admin_support_send_button")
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
}
