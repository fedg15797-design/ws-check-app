package com.example.ui.screens.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.StyledText
import com.example.ui.viewmodel.AdminUiState
import com.example.util.uiStr
import com.example.util.uiText

@Composable
fun AdminUserSearchScreen(
    state: AdminUiState,
    onSearch: (String) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    AdminScaffold(uiStr(R.string.nav_user_search), onOpenDrawer, onBackToHome) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { StyledText(uiStr(R.string.search_query_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("user_search_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                                StyledText(uiStr(R.string.cancel))
                            }
                            Button(
                                onClick = { onSearch(query) },
                                enabled = query.isNotBlank() && !state.loading,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("user_search_submit")
                            ) {
                                StyledText(uiStr(R.string.submit))
                            }
                        }
                    }
                }
            }

            if (state.searchExecutedQuery != null) {
                if (state.searchResults.isEmpty() && !state.loading) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Search,
                            message = uiStr(R.string.no_users_matching, state.searchExecutedQuery),
                            modifier = Modifier.widthIn(max = 560.dp)
                        )
                    }
                } else {
                    item {
                        StyledText(
                            text = uiText("%s: %d", uiStr(R.string.total_users), state.searchResults.size),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    items(state.searchResults, key = { it.id }) { user ->
                        UserSummaryCard(user = user)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminMessageUserScreen(
    state: AdminUiState,
    onClear: () -> Unit,
    onSend: (String, String) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onClear() }
    var userId by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }

    AdminScaffold(uiStr(R.string.nav_message_to_user), onOpenDrawer, onBackToHome) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.error?.let { ErrorBannerCard(it) }
                    state.message?.let {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                            StyledText(text = it, modifier = Modifier.fillMaxWidth().padding(14.dp))
                        }
                    }
                    OutlinedTextField(
                        value = userId,
                        onValueChange = { userId = it },
                        label = { StyledText(uiStr(R.string.user_id_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("msg_user_id_input")
                    )
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { StyledText(uiStr(R.string.message_text)) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("msg_user_text_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                            StyledText(uiStr(R.string.cancel))
                        }
                        Button(
                            onClick = { onSend(userId, text) },
                            enabled = userId.isNotBlank() && text.isNotBlank() && !state.loading,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("msg_user_submit")
                        ) {
                            StyledText(uiStr(R.string.submit))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminUserDetailScreen(
    state: AdminUiState,
    showPremiumSection: Boolean,
    onClear: () -> Unit,
    onLookup: (String) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(showPremiumSection) { onClear() }
    var userId by remember { mutableStateOf("") }
    val title = uiStr(if (showPremiumSection) R.string.nav_full_user_info else R.string.nav_user_detail)

    AdminScaffold(title, onOpenDrawer, onBackToHome) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Card(shape = MaterialTheme.shapes.extraLarge) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        state.error?.let { ErrorBannerCard(it) }
                        OutlinedTextField(
                            value = userId,
                            onValueChange = { userId = it },
                            label = { StyledText(uiStr(R.string.user_id_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("user_detail_id_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                                StyledText(uiStr(R.string.cancel))
                            }
                            Button(
                                onClick = { onLookup(userId) },
                                enabled = userId.isNotBlank() && !state.loading,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("user_detail_submit")
                            ) {
                                StyledText(uiStr(R.string.submit))
                            }
                        }
                    }
                }

                state.userDetail?.let { detail ->
                    Card(shape = MaterialTheme.shapes.extraLarge) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DetailRow(uiStr(R.string.user_id_label), detail.user.id)
                            DetailRow(uiStr(R.string.username), detail.user.username)
                            DetailRow(uiStr(R.string.email), detail.user.email)
                            DetailRow(uiStr(R.string.joined_label), detail.user.joinedAt ?: "-")
                            DetailRow(
                                uiStr(R.string.app_mode),
                                uiStr(if (detail.user.banned) R.string.status_banned_badge else R.string.status_active_badge)
                            )
                            DetailRow(
                                uiStr(R.string.admin_label),
                                uiStr(if (detail.isAdmin) R.string.yes else R.string.no)
                            )
                            DetailRow(uiStr(R.string.total_checks_label), detail.totalChecks.toString())
                            DetailRow(uiStr(R.string.todays_checks_label), detail.todayChecks.toString())
                            DetailRow(
                                uiStr(R.string.last_check_time, detail.lastCheckAt ?: "-"),
                                "Has: ${detail.lastHasCount} / No: ${detail.lastNoCount}"
                            )

                            if (showPremiumSection) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                                val p = detail.premium
                                if (p == null) {
                                    DetailRow(uiStr(R.string.premium_status_label), uiStr(R.string.no_premium))
                                } else {
                                    DetailRow(
                                        uiStr(R.string.premium_status_label),
                                        uiStr(if (p.active) R.string.active else R.string.expired)
                                    )
                                    DetailRow(uiStr(R.string.expires_on, p.expiresAt ?: "-"), "")
                                    p.dailyLimit?.let { lim ->
                                        DetailRow(uiStr(R.string.daily_limit), lim.toString())
                                    }
                                }
                            }

                            if (detail.recentChecks.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                                StyledText(uiStr(R.string.recent_5_checks), style = MaterialTheme.typography.titleMedium)
                                detail.recentChecks.take(5).forEach { chk ->
                                    Text(
                                        text = "${chk.checkedAt ?: "-"} • Total: ${chk.total} (Has ${chk.hasCount}, No ${chk.noCount})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        StyledText(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (value.isNotBlank()) {
            Text(text = value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
