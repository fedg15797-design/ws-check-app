package com.example.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.StyledText
import com.example.ui.theme.WaEmeraldDeep
import com.example.ui.theme.WaGreen
import com.example.ui.theme.WaGreenDark
import com.example.ui.viewmodel.MainUiState
import com.example.util.uiStr

@Composable
fun LoginScreen(
    state: MainUiState,
    onLogin: (String, String) -> Unit,
    onGoToRegister: () -> Unit
) {
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AuthHeader(title = uiStr(R.string.login))
            Spacer(modifier = Modifier.height(24.dp))

            Card(
                modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (!state.authError.isNullOrBlank()) {
                        ErrorBannerCard(message = state.authError)
                    }

                    OutlinedTextField(
                        value = identifier,
                        onValueChange = { identifier = it },
                        label = { StyledText(uiStr(R.string.username_or_email)) },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth().testTag("login_identifier_input")
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { StyledText(uiStr(R.string.password)) },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(
                                onClick = { passwordVisible = !passwordVisible },
                                modifier = Modifier.testTag("login_password_toggle")
                            ) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = uiStr(if (passwordVisible) R.string.hide_password else R.string.show_password)
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().testTag("login_password_input")
                    )

                    Button(
                        onClick = { onLogin(identifier, password) },
                        enabled = !state.authLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("login_submit_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        if (state.authLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            StyledText(text = uiStr(R.string.login), style = MaterialTheme.typography.titleMedium)
                        }
                    }

                    TextButton(
                        onClick = onGoToRegister,
                        modifier = Modifier.align(Alignment.CenterHorizontally).testTag("go_to_register_link")
                    ) {
                        StyledText(text = uiStr(R.string.create_new_account))
                    }
                }
            }
        }
    }
}

@Composable
fun CreateAccountScreen(
    state: MainUiState,
    onRegister: (String, String, String, String) -> Unit,
    onGoToLogin: () -> Unit
) {
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AuthHeader(title = uiStr(R.string.create_account))
            Spacer(modifier = Modifier.height(20.dp))

            Card(
                modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!state.authError.isNullOrBlank()) {
                        ErrorBannerCard(message = state.authError)
                    }

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { StyledText(uiStr(R.string.username)) },
                        leadingIcon = { Icon(Icons.Default.AlternateEmail, contentDescription = null) },
                        isError = !state.registerUsernameError.isNullOrBlank(),
                        supportingText = state.registerUsernameError?.let { err -> { StyledText(err) } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth().testTag("register_username_input")
                    )

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { StyledText(uiStr(R.string.email)) },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                        isError = !state.registerEmailError.isNullOrBlank(),
                        supportingText = state.registerEmailError?.let { err -> { StyledText(err) } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth().testTag("register_email_input")
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { StyledText(uiStr(R.string.password)) },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(
                                onClick = { showPass = !showPass },
                                modifier = Modifier.testTag("register_password_toggle")
                            ) {
                                Icon(
                                    imageVector = if (showPass) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = uiStr(if (showPass) R.string.hide_password else R.string.show_password)
                                )
                            }
                        },
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = !state.registerPasswordError.isNullOrBlank(),
                        supportingText = state.registerPasswordError?.let { err -> { StyledText(err) } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth().testTag("register_password_input")
                    )

                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { StyledText(uiStr(R.string.confirm_password)) },
                        leadingIcon = { Icon(Icons.Default.LockReset, contentDescription = null) },
                        trailingIcon = {
                            IconButton(
                                onClick = { showConfirm = !showConfirm },
                                modifier = Modifier.testTag("register_confirm_toggle")
                            ) {
                                Icon(
                                    imageVector = if (showConfirm) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = uiStr(if (showConfirm) R.string.hide_password else R.string.show_password)
                                )
                            }
                        },
                        visualTransformation = if (showConfirm) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = !state.registerConfirmError.isNullOrBlank(),
                        supportingText = state.registerConfirmError?.let { err -> { StyledText(err) } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().testTag("register_confirm_input")
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = { onRegister(username, email, password, confirmPassword) },
                        enabled = !state.authLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("register_submit_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        if (state.authLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            StyledText(text = uiStr(R.string.create_account), style = MaterialTheme.typography.titleMedium)
                        }
                    }

                    TextButton(
                        onClick = onGoToLogin,
                        modifier = Modifier.align(Alignment.CenterHorizontally).testTag("go_to_login_link")
                    ) {
                        StyledText(text = uiStr(R.string.already_have_account_login))
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthHeader(title: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier.size(68.dp),
            shape = MaterialTheme.shapes.large,
            color = WaEmeraldDeep
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = WaGreen,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        StyledText(
            text = uiStr(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            color = WaGreenDark
        )
        StyledText(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
