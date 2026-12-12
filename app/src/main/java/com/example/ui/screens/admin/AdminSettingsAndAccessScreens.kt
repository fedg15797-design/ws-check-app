package com.example.ui.screens.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.*
import com.example.ui.theme.PremiumGold
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.viewmodel.AdminUiState
import com.example.util.uiStr
import com.example.util.uiText

// --- App Settings Screens ---

@Composable
fun AdminDelaySetScreen(
    state: AdminUiState,
    onLoad: () -> Unit,
    onSave: (String) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    var delayText by remember(state.settings?.delay) { mutableStateOf(state.settings?.delay?.toString() ?: "") }

    AdminScaffold(uiStr(R.string.nav_delay_set), onOpenDrawer, onBackToHome) { padding ->
        SettingsInputCard(
            padding = padding,
            currentLabel = uiStr(R.string.current_value, "${state.settings?.delay ?: 2.5}s"),
            inputValue = delayText,
            onInputChange = { delayText = it },
            inputLabel = uiStr(R.string.delay_hint),
            keyboardType = KeyboardType.Decimal,
            state = state,
            onCancel = onCancel,
            onSave = { onSave(delayText) }
        )
    }
}

@Composable
fun AdminCheckLimitSetScreen(
    state: AdminUiState,
    onLoad: () -> Unit,
    onSave: (String) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    var limitText by remember(state.settings?.checkLimit) { mutableStateOf(state.settings?.checkLimit?.toString() ?: "0") }

    AdminScaffold(uiStr(R.string.nav_check_limit_set), onOpenDrawer, onBackToHome) { padding ->
        val currentLim = state.settings?.checkLimit ?: 0
        val currentLimDisplay = if (currentLim == 0) uiStr(R.string.unlimited) else currentLim.toString()
        SettingsInputCard(
            padding = padding,
            currentLabel = uiStr(R.string.current_value, currentLimDisplay),
            inputValue = limitText,
            onInputChange = { limitText = it },
            inputLabel = uiStr(R.string.limit_hint),
            keyboardType = KeyboardType.Number,
            state = state,
            onCancel = onCancel,
            onSave = { onSave(limitText) }
        )
    }
}

@Composable
fun AdminMessageSettingScreen(
    title: String,
    hint: String,
    currentValue: String?,
    state: AdminUiState,
    onLoad: () -> Unit,
    onSave: (String) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    var text by remember(currentValue) { mutableStateOf(currentValue.orEmpty()) }

    AdminScaffold(title, onOpenDrawer, onBackToHome) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StyledText(text = uiStr(R.string.current_value, currentValue?.ifBlank { "-" } ?: "-"))
                    state.error?.let { ErrorBannerCard(it) }
                    state.message?.let {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                            StyledText(text = it, modifier = Modifier.fillMaxWidth().padding(14.dp))
                        }
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { StyledText(hint) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                            StyledText(uiStr(R.string.cancel))
                        }
                        OutlinedButton(
                            onClick = { text = ""; onSave("") },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            StyledText(uiStr(R.string.clear))
                        }
                        Button(
                            onClick = { onSave(text) },
                            enabled = !state.loading,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            StyledText(uiStr(R.string.save))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminDailyReportSetScreen(
    state: AdminUiState,
    onLoad: () -> Unit,
    onSave: (Boolean, String) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    var enabled by remember(state.settings?.dailyReportEnabled) { mutableStateOf(state.settings?.dailyReportEnabled ?: false) }
    var hourText by remember(state.settings?.dailyReportHour) { mutableStateOf((state.settings?.dailyReportHour ?: 0).toString()) }

    AdminScaffold(uiStr(R.string.nav_daily_report_set), onOpenDrawer, onBackToHome) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    state.error?.let { ErrorBannerCard(it) }
                    state.message?.let {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                            StyledText(text = it, modifier = Modifier.fillMaxWidth().padding(14.dp))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StyledText(uiStr(R.string.nav_daily_report_set), style = MaterialTheme.typography.titleMedium)
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                    OutlinedTextField(
                        value = hourText,
                        onValueChange = { hourText = it },
                        label = { StyledText(uiStr(R.string.daily_report_hour_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                            StyledText(uiStr(R.string.cancel))
                        }
                        Button(
                            onClick = { onSave(enabled, hourText) },
                            enabled = !state.loading,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            StyledText(uiStr(R.string.save))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminSwitchSettingScreen(
    title: String,
    description: String,
    checked: Boolean,
    state: AdminUiState,
    onLoad: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    AdminScaffold(title, onOpenDrawer, onBackToHome) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    state.error?.let { ErrorBannerCard(it) }
                    state.message?.let {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                            StyledText(text = it, modifier = Modifier.fillMaxWidth().padding(14.dp))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StyledText(title, style = MaterialTheme.typography.titleMedium)
                        Switch(checked = checked, onCheckedChange = onToggle)
                    }
                    StyledText(text = description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SettingsInputCard(
    padding: PaddingValues,
    currentLabel: String,
    inputValue: String,
    onInputChange: (String) -> Unit,
    inputLabel: String,
    keyboardType: KeyboardType,
    state: AdminUiState,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StyledText(text = currentLabel, style = MaterialTheme.typography.titleMedium)
                state.error?.let { ErrorBannerCard(it) }
                state.message?.let {
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                        StyledText(text = it, modifier = Modifier.fillMaxWidth().padding(14.dp))
                    }
                }
                OutlinedTextField(
                    value = inputValue,
                    onValueChange = onInputChange,
                    label = { StyledText(inputLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                        StyledText(uiStr(R.string.cancel))
                    }
                    Button(onClick = onSave, enabled = !state.loading, modifier = Modifier.weight(1f).height(48.dp)) {
                        StyledText(uiStr(R.string.save))
                    }
                }
            }
        }
    }
}

// --- Admin Management ---

@Composable
fun AdminAddAdminScreen(
    state: AdminUiState,
    onClear: () -> Unit,
    onAddAdmin: (String) -> Unit,
    onAddAdminWithCredentials: (String, String, String) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onClear() }
    var mode by remember { mutableIntStateOf(0) } // 0 = credentials, 1 = userId
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var userId by remember { mutableStateOf("") }

    AdminScaffold(uiStr(R.string.nav_add_admin), onOpenDrawer, onBackToHome) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = mode == 0,
                            onClick = { mode = 0; onClear() },
                            label = { StyledText(uiStr(R.string.add_admin_mode_credentials), maxLines = 1) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("add_admin_tab_credentials")
                        )
                        FilterChip(
                            selected = mode == 1,
                            onClick = { mode = 1; onClear() },
                            label = { StyledText(uiStr(R.string.add_admin_mode_userid), maxLines = 1) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("add_admin_tab_userid")
                        )
                    }

                    state.error?.let { ErrorBannerCard(it) }
                    state.message?.let {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                            StyledText(text = it, modifier = Modifier.fillMaxWidth().padding(14.dp))
                        }
                    }

                    if (mode == 0) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { StyledText(uiStr(R.string.username)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("add_admin_username_input")
                        )
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { StyledText(uiStr(R.string.email)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("add_admin_email_input")
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { StyledText(uiStr(R.string.password)) },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = uiStr(if (passwordVisible) R.string.hide_password else R.string.show_password)
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("add_admin_password_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                                StyledText(uiStr(R.string.cancel))
                            }
                            Button(
                                onClick = { onAddAdminWithCredentials(username, email, password) },
                                enabled = username.isNotBlank() && email.isNotBlank() && password.isNotBlank() && !state.loading,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("add_admin_submit")
                            ) {
                                StyledText(uiStr(R.string.submit))
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = userId,
                            onValueChange = { userId = it },
                            label = { StyledText(uiStr(R.string.user_id_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("add_admin_id_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                                StyledText(uiStr(R.string.cancel))
                            }
                            Button(
                                onClick = { onAddAdmin(userId) },
                                enabled = userId.isNotBlank() && !state.loading,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("add_admin_id_submit")
                            ) {
                                StyledText(uiStr(R.string.submit))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminRemoveAdminScreen(
    state: AdminUiState,
    onLoadAdmins: () -> Unit,
    onRemoveAdmin: (String) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoadAdmins() }
    var userId by remember { mutableStateOf("") }
    var pendingRemoveId by remember { mutableStateOf<String?>(null) }

    pendingRemoveId?.let { target ->
        ConfirmDialog(
            title = uiStr(R.string.nav_remove_admin),
            message = uiStr(R.string.remove_admin_confirm),
            isDestructive = true,
            onConfirm = { pendingRemoveId = null; onRemoveAdmin(target) },
            onDismiss = { pendingRemoveId = null }
        )
    }

    AdminScaffold(uiStr(R.string.nav_remove_admin), onOpenDrawer, onBackToHome) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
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
                            modifier = Modifier.fillMaxWidth().testTag("remove_admin_id_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                                StyledText(uiStr(R.string.cancel))
                            }
                            Button(
                                onClick = { pendingRemoveId = userId },
                                enabled = userId.isNotBlank() && !state.loading,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("remove_admin_submit")
                            ) {
                                StyledText(uiStr(R.string.submit))
                            }
                        }
                    }
                }
            }
            items(state.admins, key = { it.userId }) { admin ->
                Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${if (admin.isRoot) "🔒 " else ""}${admin.username} (#${admin.userId})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            admin.email?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }
                            if (admin.isRoot) {
                                StyledText(
                                    text = uiStr(R.string.permanent_root_admin),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (admin.isRoot) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        } else {
                            TextButton(onClick = { pendingRemoveId = admin.userId }) {
                                StyledText(uiStr(R.string.delete), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminListScreen(
    state: AdminUiState,
    onLoad: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    AdminScaffold(uiStr(R.string.nav_admin_list), onOpenDrawer, onBackToHome) { padding ->
        if (state.loading && state.admins.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(state.admins, key = { it.userId }) { admin ->
                    Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${if (admin.isRoot) "🔒 " else ""}${admin.username} (#${admin.userId})",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                admin.email?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }
                                if (admin.isRoot) {
                                    StyledText(
                                        text = uiStr(R.string.permanent_root_admin),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

// --- Premium Users ---

@Composable
fun AdminAddPremiumScreen(
    state: AdminUiState,
    isValidDuration: (String) -> Boolean,
    onClear: () -> Unit,
    onLoadSummary: () -> Unit,
    onGrant: (String, String, Int) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onClear(); onLoadSummary() }
    var step by remember { mutableIntStateOf(1) }
    var userId by remember { mutableStateOf("") }
    var duration by remember { mutableStateOf("") }
    var limitText by remember { mutableStateOf("") }
    var localErr by remember { mutableStateOf<String?>(null) }

    val errDurationMsg = uiStr(R.string.enter_valid_duration)
    val errLimitMsg = uiStr(R.string.enter_valid_limit)

    AdminScaffold(uiStr(R.string.nav_add_premium), onOpenDrawer, onBackToHome) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PremiumSummaryCard(state.premiumList?.total ?: 0, state.premiumList?.activeCount ?: 0)

                Card(shape = MaterialTheme.shapes.extraLarge) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StyledText(
                            text = uiStr(R.string.step_n_of_3, step),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )

                        localErr?.let { ErrorBannerCard(it) }
                        state.error?.let { ErrorBannerCard(it) }

                        val granted = state.grantedPremium
                        if (granted != null) {
                            Surface(shape = MaterialTheme.shapes.large, color = PremiumGold.copy(alpha = 0.15f)) {
                                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StyledText(uiStr(R.string.premium_access_granted_title), style = MaterialTheme.typography.titleMedium, color = PremiumGold)
                                    granted.user?.let {
                                        Text("${it.id} • ${it.username} • ${it.email}")
                                    }
                                    Text("Duration: ${granted.duration ?: duration}")
                                    Text("Expires: ${granted.expiresAt ?: "-"}")
                                    Text("Daily Limit: ${granted.dailyLimit}")
                                }
                            }
                        }

                        when (step) {
                            1 -> {
                                OutlinedTextField(
                                    value = userId,
                                    onValueChange = { userId = it; localErr = null },
                                    label = { StyledText(uiStr(R.string.user_id_label)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("premium_step1_userid")
                                )
                            }
                            2 -> {
                                OutlinedTextField(
                                    value = duration,
                                    onValueChange = { duration = it; localErr = null },
                                    label = { StyledText(uiStr(R.string.duration_hint)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("premium_step2_duration")
                                )
                            }
                            3 -> {
                                OutlinedTextField(
                                    value = limitText,
                                    onValueChange = { limitText = it; localErr = null },
                                    label = { StyledText(uiStr(R.string.daily_limit)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("premium_step3_limit")
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                                StyledText(uiStr(R.string.cancel))
                            }
                            Button(
                                onClick = {
                                    localErr = null
                                    when (step) {
                                        1 -> if (userId.isNotBlank()) step = 2
                                        2 -> if (isValidDuration(duration)) step = 3 else localErr = errDurationMsg
                                        3 -> {
                                            val lim = limitText.trim().toIntOrNull()
                                            if (lim == null || lim < 1) {
                                                localErr = errLimitMsg
                                            } else {
                                                onGrant(userId, duration, lim)
                                            }
                                        }
                                    }
                                },
                                enabled = !state.loading,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("premium_next_submit")
                            ) {
                                StyledText(uiStr(if (step < 3) R.string.next else R.string.submit))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminRemovePremiumScreen(
    state: AdminUiState,
    onLoad: () -> Unit,
    onRemove: (String) -> Unit,
    onCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    var userId by remember { mutableStateOf("") }
    var pendingRemoveId by remember { mutableStateOf<String?>(null) }

    pendingRemoveId?.let { target ->
        ConfirmDialog(
            title = uiStr(R.string.nav_remove_premium),
            message = uiStr(R.string.remove_premium_confirm),
            isDestructive = true,
            onConfirm = { pendingRemoveId = null; onRemove(target) },
            onDismiss = { pendingRemoveId = null }
        )
    }

    AdminScaffold(uiStr(R.string.nav_remove_premium), onOpenDrawer, onBackToHome) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                PremiumSummaryCard(state.premiumList?.total ?: 0, state.premiumList?.activeCount ?: 0)
            }
            item {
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
                            modifier = Modifier.fillMaxWidth().testTag("remove_premium_id_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(48.dp)) {
                                StyledText(uiStr(R.string.cancel))
                            }
                            Button(
                                onClick = { pendingRemoveId = userId },
                                enabled = userId.isNotBlank() && !state.loading,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("remove_premium_submit")
                            ) {
                                StyledText(uiStr(R.string.submit))
                            }
                        }
                    }
                }
            }
            items(state.premiumList?.users.orEmpty(), key = { it.userId }) { p ->
                Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${p.username} (#${p.userId})", style = MaterialTheme.typography.titleMedium)
                            Text("Expires: ${p.expiresAt ?: "-"} • Limit: ${p.dailyLimit}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { pendingRemoveId = p.userId }) {
                            StyledText(uiStr(R.string.delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminPremiumListScreen(
    state: AdminUiState,
    onLoad: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToHome: () -> Unit
) {
    LaunchedEffect(Unit) { onLoad() }
    AdminScaffold(uiStr(R.string.nav_premium_list), onOpenDrawer, onBackToHome) { padding ->
        val list = state.premiumList?.users.orEmpty()
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                PremiumSummaryCard(state.premiumList?.total ?: 0, state.premiumList?.activeCount ?: 0)
            }
            if (list.isEmpty() && !state.loading) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Star,
                        message = uiStr(R.string.no_premium_users),
                        modifier = Modifier.widthIn(max = 560.dp)
                    )
                }
            } else {
                items(list, key = { it.userId }) { p ->
                    Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${p.username} (#${p.userId})", style = MaterialTheme.typography.titleMedium)
                                Text("Expires: ${p.expiresAt ?: "-"} • Limit: ${p.dailyLimit}", style = MaterialTheme.typography.bodySmall)
                            }
                            StyledText(
                                text = uiStr(if (p.active) R.string.active else R.string.expired),
                                color = if (p.active) StatusSuccess else StatusDanger,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PremiumSummaryCard(total: Int, active: Int) {
    Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(total.toString(), style = MaterialTheme.typography.headlineSmall, color = PremiumGold)
                StyledText(uiStr(R.string.total_premium_users), style = MaterialTheme.typography.labelSmall)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(active.toString(), style = MaterialTheme.typography.headlineSmall, color = StatusSuccess)
                StyledText(uiStr(R.string.currently_active), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
