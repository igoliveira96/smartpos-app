package com.igorgoulart.smartpos.ui.assistant

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igorgoulart.smartpos.core.ui.R
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.ui.UiText
import com.igorgoulart.smartpos.ui.theme.SmartPOSTheme

@Composable
fun AssistantScreen(
    state: AssistantUiState,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onSend: () -> Unit,
    onClear: () -> Unit
) {
    BackHandler(onBack = onBack)
    var clearDialogVisible by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val lowStock = stringResource(R.string.assistant_low_stock_prompt)
    val entry = stringResource(R.string.assistant_entry_prompt)
    val hasMessages = state.messages.isNotEmpty()
    val rows = state.messages.size + (if (state.sending) 1 else 0) + (if (state.error != null) 1 else 0)
    LaunchedEffect(rows) {
        if (rows > 0 && hasMessages) listState.animateScrollToItem(rows - 1)
    }

    if (clearDialogVisible && state.canClear) {
        AlertDialog(
            onDismissRequest = { clearDialogVisible = false },
            title = { Text(stringResource(R.string.assistant_clear_chat)) },
            text = { Text(stringResource(R.string.assistant_clear_chat_description)) },
            confirmButton = {
                TextButton(onClick = {
                    clearDialogVisible = false
                    onClear()
                }, modifier = Modifier.testTag("assistant-confirm-clear")) {
                    Text(stringResource(R.string.clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { clearDialogVisible = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("assistant-back")) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
                }
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primary) {
                    Icon(painterResource(R.drawable.ic_sparkle), null, Modifier.padding(10.dp).size(22.dp), tint = Color.White)
                }
                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                    Text(stringResource(R.string.assistant_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    state.unit?.let { Text(it.name, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp) }
                }
                IconButton(
                    onClick = { clearDialogVisible = true },
                    enabled = state.canClear,
                    modifier = Modifier.testTag("assistant-clear")
                ) {
                    Icon(painterResource(R.drawable.ic_trash), stringResource(R.string.assistant_clear_chat))
                }
            }
            HorizontalDivider()
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("assistant-conversation"),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(vertical = 20.dp)
            ) {
                if (!hasMessages) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.assistant_welcome), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.assistant_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Suggestion(R.string.assistant_low_stock_title, lowStock) { onEdit(lowStock) }
                            Suggestion(R.string.assistant_entry_title, entry) { onEdit(entry) }
                        }
                    }
                }
                items(state.messages) { message -> MessageBubble(message) }
                if (state.sending) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("assistant-loading")) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(stringResource(R.string.assistant_waiting))
                        }
                    }
                }
                state.error?.let { error ->
                    item {
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
                            Text(error.asString(), Modifier.padding(12.dp).testTag("assistant-error").semantics { liveRegion = LiveRegionMode.Polite },
                                color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = state.composer,
                    onValueChange = onEdit,
                    modifier = Modifier.weight(1f).testTag("assistant-input"),
                    placeholder = { Text(stringResource(R.string.assistant_hint)) },
                    minLines = 1,
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    isError = state.composer.trim().length > ASSISTANT_MESSAGE_LIMIT,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (state.canSend) onSend() }),
                    supportingText = if (state.composer.trim().length > ASSISTANT_MESSAGE_LIMIT) {
                        { Text(stringResource(R.string.assistant_message_limit, ASSISTANT_MESSAGE_LIMIT)) }
                    } else null
                )
                Button(onClick = onSend, enabled = state.canSend, modifier = Modifier.heightIn(min = 52.dp).testTag("assistant-send")) {
                    Text(stringResource(R.string.assistant_send))
                }
            }
        }
    }
}

@Composable
private fun Suggestion(title: Int, prompt: String, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.ic_product), null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(title), fontWeight = FontWeight.SemiBold)
                Text(prompt, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (message.fromUser) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            color = if (message.fromUser) MaterialTheme.colorScheme.primary else Color.White,
            contentColor = if (message.fromUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(0.88f)
        ) {
            Text(message.text, Modifier.padding(14.dp), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun EmptyPreview() = AssistantPreview(AssistantUiState())

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ConversationPreview() = AssistantPreview(AssistantUiState(messages = listOf(
    ChatMessage("Quais produtos estão com estoque baixo?", true), ChatMessage("Há dois produtos com estoque baixo.", false)
)))

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun LoadingPreview() = AssistantPreview(AssistantUiState(messages = listOf(ChatMessage("Consulte o estoque.", true)), sending = true))

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ErrorPreview() = AssistantPreview(AssistantUiState(messages = listOf(ChatMessage("Consulte o estoque.", true)), error = UiText(R.string.assistant_uncertain_outcome)))

@Composable
private fun AssistantPreview(state: AssistantUiState) {
    SmartPOSTheme {
        AssistantScreen(state.copy(open = true, unit = StoreUnit("preview", "Loja Centro", "CTR", true)), {}, {}, {}, {})
    }
}
