package com.igorgoulart.smartpos.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.data.UserProfile
import com.igorgoulart.smartpos.BuildConfig
import com.igorgoulart.smartpos.R
import com.igorgoulart.smartpos.ui.theme.SmartPOSTheme
import com.igorgoulart.smartpos.ui.theme.WindowsBlue
import com.igorgoulart.smartpos.ui.home.HomeScreen
import com.igorgoulart.smartpos.ui.home.HomeUiState

@Composable
fun SmartPosScreen(
    state: AuthUiState,
    email: String?,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    homeState: HomeUiState = HomeUiState(loading = false),
    onHomeRefresh: () -> Unit = {},
    onUnitSelected: (String) -> Unit = {},
    authenticatedContent: (@Composable () -> Unit)? = null
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        if (state.initializing) {
            StartupScreen()
        } else {
            Box {
                FluentBackground()
                if (email != null) {
                    if (authenticatedContent != null) authenticatedContent()
                    else HomeScreen(homeState, state, onHomeRefresh, onUnitSelected, onLogout)
                } else {
                    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 24.dp)) {
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            val compact = maxHeight < 600.dp
                            Column(
                                Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = if (compact) 16.dp else 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                BrandHeader(stringResource(R.string.login_subtitle), compact)
                                Spacer(Modifier.height(if (compact) 24.dp else 32.dp))
                                LoginForm(state, onEmailChanged, onPasswordChanged, onLogin)
                            }
                        }
                        TerminalFooter()
                    }
                }
            }
        }
    }
}

@Composable
private fun StartupScreen() {
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        SmartPosLogo(size = 160.dp, shape = CircleShape)
        CircularProgressIndicator(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp).size(24.dp),
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 2.dp
        )
    }
}

@Composable
private fun BrandHeader(subtitle: String, compact: Boolean) {
    SmartPosLogo(if (compact) 52.dp else 76.dp)
    Spacer(Modifier.height(if (compact) 8.dp else 12.dp))
    Text("SmartPOS", fontSize = if (compact) 32.sp else 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
    Spacer(Modifier.height(4.dp))
    Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = if (compact) 16.sp else 17.sp, textAlign = TextAlign.Center)
}

@Composable
private fun LoginForm(state: AuthUiState, onEmailChanged: (String) -> Unit, onPasswordChanged: (String) -> Unit, onLogin: () -> Unit) {
    var passwordVisible by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    val enabled = !state.busy
    Column(Modifier.fillMaxWidth()) {
        FieldLabel(stringResource(R.string.user))
        OutlinedTextField(
            value = state.email,
            onValueChange = onEmailChanged,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            placeholder = { Text(stringResource(R.string.email_hint), fontSize = 16.sp) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_person), contentDescription = null, modifier = Modifier.size(22.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            colors = fieldColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)
        )
        Spacer(Modifier.height(20.dp))
        FieldLabel(stringResource(R.string.password))
        OutlinedTextField(
            value = state.password,
            onValueChange = onPasswordChanged,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            placeholder = { Text(stringResource(R.string.password_hint), fontSize = 16.sp) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_lock), contentDescription = null, modifier = Modifier.size(22.dp)) },
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }, enabled = enabled) {
                    Icon(painterResource(if (passwordVisible) R.drawable.ic_eye_off else R.drawable.ic_eye), contentDescription = if (passwordVisible) stringResource(R.string.password_hide) else stringResource(R.string.password_show), modifier = Modifier.size(22.dp))
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            colors = fieldColors(),
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (enabled) onLogin() })
        )
        Feedback(state)
        Spacer(Modifier.height(24.dp))
        PrimaryButton(if (state.busy) stringResource(R.string.signing_in) else stringResource(R.string.sign_in), state.busy, onLogin)
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = { showHelp = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.need_help), fontSize = 15.sp)
        }
    }
    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(stringResource(R.string.login_help_title)) },
            text = { Text(stringResource(R.string.login_help)) },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text(stringResource(R.string.got_it)) } }
        )
    }
}

@Composable
private fun PrimaryButton(label: String, busy: Boolean, onClick: () -> Unit, icon: Int? = null) {
    Button(
        onClick = onClick,
        enabled = !busy,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = WindowsBlue),
        modifier = Modifier.fillMaxWidth().height(56.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            Spacer(Modifier.width(10.dp))
        } else if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FieldLabel(label: String) {
    Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Feedback(state: AuthUiState) {
    val message = state.error ?: state.notice ?: return
    Text(
        message.asString(),
        color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }
    )
}

@Composable
private fun TerminalFooter() {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        HorizontalDivider(color = Color(0xFFE0E3EB))
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.terminal_footer), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    unfocusedContainerColor = Color.White.copy(alpha = 0.6f),
    focusedContainerColor = Color.White,
    unfocusedBorderColor = Color(0xFFCDD2DE),
    focusedBorderColor = WindowsBlue,
    unfocusedLeadingIconColor = Color(0xFF606775),
    unfocusedTrailingIconColor = Color(0xFF606775)
)

@Composable
private fun FluentBackground() {
    Canvas(Modifier.fillMaxWidth().height(240.dp)) {
        val width = size.width
        val height = size.height
        drawPath(Path().apply {
            moveTo(width * 0.22f, 0f)
            lineTo(width, 0f)
            lineTo(width, height * 0.76f)
            cubicTo(width * 0.68f, height * 0.80f, width * 0.46f, height * 0.32f, width * 0.22f, 0f)
            close()
        }, Color(0xFFE3EFFF))
        drawPath(Path().apply {
            moveTo(width * 0.48f, 0f)
            lineTo(width, 0f)
            lineTo(width, height * 0.28f)
            cubicTo(width * 0.83f, height * 0.32f, width * 0.69f, height * 0.60f, width * 0.48f, 0f)
            close()
        }, Color(0xFFCCE2FF).copy(alpha = 0.65f))
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun LoginPreview() {
    SmartPOSTheme { SmartPosScreen(AuthUiState(initializing = false), null, {}, {}, {}, {}) }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun HomePreview() {
    val unit = StoreUnit("preview-unit", "Loja Centro", "CTR-001", true)
    val home = HomeUiState(
        loading = false,
        profile = UserProfile("preview-user", "Alex Example", "alex@example.com", true),
        units = listOf(unit),
        selectedUnitId = unit.id
    )
    SmartPOSTheme { SmartPosScreen(AuthUiState(initializing = false), home.profile?.email, {}, {}, {}, {}, home) }
}
