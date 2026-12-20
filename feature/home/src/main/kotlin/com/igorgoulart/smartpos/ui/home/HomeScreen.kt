package com.igorgoulart.smartpos.ui.home

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.igorgoulart.smartpos.core.ui.R
import com.igorgoulart.smartpos.ui.AuthUiState
import com.igorgoulart.smartpos.ui.SmartPosLogo
import com.igorgoulart.smartpos.ui.theme.WindowsBlue

private val Border = Color(0xFFCDD2DE)
private val BlueSurface = Color(0xFFE8F2FF)

@Composable
fun HomeScreen(
    state: HomeUiState,
    authState: AuthUiState,
    onRefresh: () -> Unit,
    onUnitSelected: (String) -> Unit,
    onLogout: () -> Unit,
    onNewSale: (() -> Unit)? = null,
    onProducts: (() -> Unit)? = null,
    onSales: (() -> Unit)? = null
) {
    var unitsVisible by remember { mutableStateOf(false) }
    var accountVisible by remember { mutableStateOf(false) }
    var settingsVisible by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val compact = maxHeight < 700.dp
        Column(Modifier.widthIn(max = 520.dp).fillMaxSize().align(Alignment.TopCenter).padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                SmartPosLogo(32.dp)
                Spacer(Modifier.width(10.dp))
                Text("SmartPOS", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = { accountVisible = true }, enabled = state.profile != null && !authState.busy) {
                    HomeIcon(R.drawable.ic_person, description = stringResource(R.string.my_account))
                }
            }
            if (state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = WindowsBlue)
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 24.dp)
            ) {
                UnitCard(state, !authState.busy) { unitsVisible = true }
                val error = state.error ?: authState.error
                if (error != null) {
                    Surface(color = Color(0xFFFFEDEA), shape = RoundedCornerShape(8.dp)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(error.asString(), color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                            TextButton(onClick = onRefresh, enabled = !state.refreshing && !authState.busy) { Text(stringResource(R.string.retry)) }
                        }
                    }
                }
                Column {
                    val name = state.profile?.name?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() }
                    Text(if (name == null) stringResource(R.string.hello) else stringResource(R.string.hello_name, name), fontSize = if (compact) 26.sp else 30.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.home_prompt), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
                }
                Button(
                    onClick = { onNewSale?.invoke() },
                    enabled = onNewSale != null && state.selectedUnit != null && !authState.busy,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(disabledContainerColor = Color(0xFFDDE7F3), disabledContentColor = Color(0xFF697A90)),
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    HomeIcon(R.drawable.ic_add, color = if (onNewSale != null && state.selectedUnit != null) Color.White else Color(0xFF697A90), modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.new_sale), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    if (onNewSale == null) Text(stringResource(R.string.coming_soon), fontSize = 11.sp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.shortcuts), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Shortcut(stringResource(R.string.products), R.drawable.ic_product, onProducts != null && state.selectedUnit != null && !authState.busy, compact, Modifier.weight(1f)) { onProducts?.invoke() }
                        Shortcut(stringResource(R.string.sales), R.drawable.ic_receipt, onSales != null && state.selectedUnit != null && !authState.busy, compact, Modifier.weight(1f)) { onSales?.invoke() }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Shortcut(stringResource(R.string.locations), R.drawable.ic_store, !state.loading && !authState.busy && state.profile != null, compact, Modifier.weight(1f), highlighted = true) { unitsVisible = true }
                        Shortcut(stringResource(R.string.settings), R.drawable.ic_settings, state.profile != null && !authState.busy, compact, Modifier.weight(1f)) { settingsVisible = true }
                    }
                }
            }
            HorizontalDivider(color = Border.copy(alpha = 0.65f))
            TextButton(onClick = onLogout, enabled = !authState.busy, modifier = Modifier.height(48.dp)) {
                if (authState.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else HomeIcon(R.drawable.ic_logout, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(if (authState.busy) stringResource(R.string.signing_out) else stringResource(R.string.sign_out), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(R.string.version, LocalContext.current.packageManager.getPackageInfo(LocalContext.current.packageName, 0).versionName.orEmpty()), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp))
        }
    }
    if (unitsVisible) {
        UnitSheet(state, onDismiss = { unitsVisible = false }, onConfirm = {
            onUnitSelected(it)
            unitsVisible = false
        }, onRefresh = onRefresh)
    }
    if (accountVisible || settingsVisible) {
        AlertDialog(
            onDismissRequest = { accountVisible = false; settingsVisible = false },
            title = { Text(if (settingsVisible) stringResource(R.string.settings) else stringResource(R.string.my_account)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.account), fontWeight = FontWeight.SemiBold)
                    Text(state.profile?.name.orEmpty())
                    Text(state.profile?.email.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text(stringResource(R.string.current_location), fontWeight = FontWeight.SemiBold)
                    Text(state.selectedUnit?.let { "${it.name} · ${it.code}" } ?: stringResource(R.string.no_location_selected))
                }
            },
            confirmButton = { TextButton(onClick = { accountVisible = false; settingsVisible = false }) { Text(stringResource(R.string.close)) } },
            dismissButton = {
                TextButton(onClick = { onRefresh(); accountVisible = false; settingsVisible = false }, enabled = !state.refreshing) { Text(stringResource(R.string.refresh_data)) }
            }
        )
    }
}

@Composable
private fun UnitCard(state: HomeUiState, enabled: Boolean, onClick: () -> Unit) {
    val canSwitch = enabled && state.units.size > 1 && !state.loading
    val switchDescription = stringResource(R.string.switch_location)
    Surface(
        color = Color.White.copy(alpha = 0.7f), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, Border),
        modifier = Modifier.fillMaxWidth().testTag("unit-selector").then(
            if (canSwitch) Modifier.clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = switchDescription } else Modifier
        )
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            HomeIcon(R.drawable.ic_store, modifier = Modifier.size(30.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.current_location), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    state.selectedUnit?.name ?: when {
                        state.loading -> stringResource(R.string.loading_locations)
                        state.profile == null -> stringResource(R.string.location_unavailable)
                        else -> stringResource(R.string.no_locations)
                    },
                    fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Text(state.selectedUnit?.code ?: if (state.profile == null) "" else stringResource(R.string.request_access), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (canSwitch) HomeIcon(R.drawable.ic_chevron_down, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun Shortcut(label: String, icon: Int, enabled: Boolean, compact: Boolean, modifier: Modifier, highlighted: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick, enabled = enabled,
        shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, if (highlighted) Color(0xFF98C6FF) else Border),
        color = if (highlighted) BlueSurface else Color.White.copy(alpha = 0.65f),
        modifier = modifier.heightIn(min = if (compact) 76.dp else 88.dp)
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HomeIcon(icon, color = if (highlighted) WindowsBlue else if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF9AA3B2), modifier = Modifier.size(25.dp))
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (enabled) MaterialTheme.colorScheme.onSurface else Color(0xFF7C8798))
                if (!enabled && !highlighted && label != stringResource(R.string.settings)) Text(stringResource(R.string.coming_soon), fontSize = 11.sp, color = Color(0xFF7C8798))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitSheet(state: HomeUiState, onDismiss: () -> Unit, onConfirm: (String) -> Unit, onRefresh: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var candidate by remember(state.units, state.selectedUnitId) { mutableStateOf(state.selectedUnitId) }
    val filtered = state.units.filter { it.name.contains(query.trim(), true) || it.code.contains(query.trim(), true) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).imePadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (state.units.size > 1) stringResource(R.string.switch_location) else stringResource(R.string.my_locations), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.choose_location), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
                IconButton(onClick = onDismiss) { HomeIcon(R.drawable.ic_close, description = stringResource(R.string.close_location_selection)) }
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, placeholder = { Text(stringResource(R.string.search_location)) },
                leadingIcon = { HomeIcon(R.drawable.ic_search) }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Border, focusedBorderColor = WindowsBlue)
            )
            if (filtered.isEmpty()) {
                Column(Modifier.weight(1f, fill = false).fillMaxWidth().padding(vertical = 24.dp)) {
                    Text(if (state.units.isEmpty()) stringResource(R.string.no_assigned_locations) else stringResource(R.string.location_not_found), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (state.units.isEmpty()) TextButton(onClick = onRefresh, enabled = !state.refreshing) { Text(stringResource(R.string.refresh_locations)) }
                }
            } else {
                LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = { it.id }) { unit ->
                        val selected = candidate == unit.id
                        Surface(
                            shape = RoundedCornerShape(8.dp), color = if (selected) BlueSurface else Color.White,
                            border = BorderStroke(1.dp, if (selected) Color(0xFF98C6FF) else Border),
                            modifier = Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) { candidate = unit.id }
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                HomeIcon(R.drawable.ic_store, color = if (selected) WindowsBlue else MaterialTheme.colorScheme.onSurfaceVariant)
                                Column(Modifier.weight(1f)) {
                                    Text(unit.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(unit.code, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (selected) HomeIcon(R.drawable.ic_check, color = WindowsBlue)
                            }
                        }
                    }
                }
            }
            Button(
                onClick = { candidate?.let(onConfirm) }, enabled = state.units.any { it.id == candidate },
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(8.dp)
            ) { Text(stringResource(R.string.confirm_location), fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun HomeIcon(icon: Int, modifier: Modifier = Modifier, description: String? = null, color: Color = MaterialTheme.colorScheme.onSurface) {
    Icon(painterResource(icon), contentDescription = description, tint = color, modifier = modifier.size(24.dp))
}
