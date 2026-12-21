package com.igorgoulart.smartpos.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igorgoulart.smartpos.core.ui.R
import com.igorgoulart.smartpos.ui.AuthUiState
import com.igorgoulart.smartpos.ui.SmartPosLogo
import com.igorgoulart.smartpos.ui.theme.WindowBackground
import com.igorgoulart.smartpos.ui.theme.WindowsBlue
import kotlinx.coroutines.launch

internal val HomeBorder = Color(0xFFCDD2DE)
internal val HomeBlueSurface = Color(0xFFE8F2FF)

@Composable
fun HomeScreen(
    state: HomeUiState,
    authState: AuthUiState,
    onRefresh: () -> Unit,
    onUnitSelected: (String) -> Unit,
    onLogout: () -> Unit,
    onProducts: (() -> Unit)? = null,
    onSales: (() -> Unit)? = null,
    catalog: HomeCatalogUiState = HomeCatalogUiState(),
    onSearch: (String) -> Unit = {},
    onQuantityChange: (String, Int) -> Unit = { _, _ -> },
    onCheckout: (() -> Unit)? = null,
    onRefreshCatalog: () -> Unit = onRefresh,
    onAssistant: (() -> Unit)? = null
) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var settingsVisible by rememberSaveable { mutableStateOf(false) }
    var unitsVisible by remember { mutableStateOf(false) }
    var accountVisible by remember { mutableStateOf(false) }
    val canAccessUnit = state.selectedUnit != null && !authState.busy

    BackHandler(enabled = settingsVisible && !unitsVisible && !accountVisible) { settingsVisible = false }
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = !settingsVisible,
        scrimColor = Color(0xFF071529).copy(alpha = 0.58f),
        drawerContent = {
            ModalDrawerSheet(
                drawerState = drawer,
                modifier = Modifier.width(280.dp),
                drawerContainerColor = WindowBackground
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SmartPosLogo(36.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("SmartPOS", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                }
                DrawerOption(R.string.new_sale, R.drawable.ic_basket, selected = true) {
                    scope.launch { drawer.close() }
                }
                DrawerOption(R.string.sales_history, R.drawable.ic_receipt, enabled = canAccessUnit && onSales != null) {
                    scope.launch { drawer.close(); onSales?.invoke() }
                }
                DrawerOption(R.string.settings, R.drawable.ic_settings) {
                    scope.launch { drawer.close(); settingsVisible = true }
                }
            }
        }
    ) {
        if (settingsVisible) {
            SettingsScreen(
                state, authState,
                onBack = { settingsVisible = false },
                onRefresh = onRefresh,
                onLogout = onLogout,
                onUnits = { unitsVisible = true },
                onAccount = { accountVisible = true },
                onProducts = onProducts,
                onSales = onSales
            )
        } else {
            SaleCatalogScreen(
                state, authState, catalog,
                onMenu = {
                    focus.clearFocus()
                    scope.launch { drawer.open() }
                },
                onSearch, onQuantityChange, onCheckout, onRefreshCatalog, onRefresh,
                onAssistant = if (canAccessUnit && state.selectedUnit?.active == true) onAssistant else null
            )
        }
    }
    if (unitsVisible) {
        UnitSheet(state, onDismiss = { unitsVisible = false }, onConfirm = {
            onUnitSelected(it)
            unitsVisible = false
        }, onRefresh = onRefresh)
    }
    if (accountVisible) {
        AlertDialog(
            onDismissRequest = { accountVisible = false },
            title = { Text(stringResource(R.string.my_account)) },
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
            confirmButton = { TextButton(onClick = { accountVisible = false }) { Text(stringResource(R.string.close)) } },
            dismissButton = {
                TextButton(onClick = { onRefresh(); accountVisible = false }, enabled = !state.refreshing) { Text(stringResource(R.string.refresh_data)) }
            }
        )
    }
}

@Composable
private fun DrawerOption(label: Int, icon: Int, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val color = when {
        selected -> WindowsBlue
        enabled -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    }
    Surface(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics { this.selected = selected },
        color = if (selected) HomeBlueSurface else Color.Transparent,
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HomeIcon(icon, color = color)
            Text(stringResource(label), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = color)
        }
    }
}

@Composable
private fun SettingsScreen(
    state: HomeUiState,
    authState: AuthUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    onUnits: () -> Unit,
    onAccount: () -> Unit,
    onProducts: (() -> Unit)?,
    onSales: (() -> Unit)?
) {
    val name = state.profile?.name?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() }
    val unitEnabled = state.selectedUnit != null && !authState.busy
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxSize().align(Alignment.TopCenter).padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { HomeIcon(R.drawable.ic_arrow_back, description = stringResource(R.string.back)) }
                Text(stringResource(R.string.settings), fontSize = 23.sp, fontWeight = FontWeight.Bold)
            }
            if (state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (name == null) stringResource(R.string.hello) else stringResource(R.string.hello_name, name), fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    state.profile?.email?.let { Text(it, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                UnitCard(state, !authState.busy, onUnits)
                (state.error ?: authState.error)?.let { HomeError(it, onRefresh, !state.refreshing && !authState.busy) }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.shortcuts), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    SettingsGroup {
                        SettingsRow(R.string.manage_products, R.drawable.ic_product, unitEnabled && onProducts != null) { onProducts?.invoke() }
                        HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = HomeBorder)
                        SettingsRow(R.string.sales_history, R.drawable.ic_receipt, unitEnabled && onSales != null) { onSales?.invoke() }
                        HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = HomeBorder)
                        SettingsRow(R.string.my_account, R.drawable.ic_person, state.profile != null && !authState.busy, onAccount)
                    }
                }
                SettingsGroup {
                    SettingsRow(R.string.refresh_data, R.drawable.ic_refresh, !state.refreshing && !authState.busy, onRefresh)
                }
            }
            OutlinedButton(
                onClick = onLogout, enabled = !authState.busy,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, HomeBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White.copy(alpha = 0.75f), contentColor = WindowsBlue
                ),
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).heightIn(min = 52.dp)
            ) {
                if (authState.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else HomeIcon(R.drawable.ic_logout, color = WindowsBlue)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(if (authState.busy) R.string.signing_out else R.string.sign_out), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = Color.White.copy(alpha = 0.75f), shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, HomeBorder), modifier = Modifier.fillMaxWidth()
    ) { Column(content = content) }
}

@Composable
private fun SettingsRow(label: Int, icon: Int, enabled: Boolean, onClick: () -> Unit) {
    val text = stringResource(label)
    val ink = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        HomeIcon(icon, color = if (enabled) WindowsBlue else ink)
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ink, modifier = Modifier.weight(1f))
        HomeIcon(R.drawable.ic_chevron_right, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun UnitCard(state: HomeUiState, enabled: Boolean, onClick: () -> Unit) {
    val canSwitch = enabled && state.units.size > 1 && !state.loading
    val canOpenEmpty = enabled && state.units.isEmpty() && state.profile != null && !state.loading
    val actionDescription = stringResource(if (canSwitch) R.string.switch_location else R.string.locations)
    Surface(
        color = Color.White.copy(alpha = 0.75f), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, HomeBorder),
        modifier = Modifier.fillMaxWidth().testTag("unit-selector").then(
            if (canSwitch || canOpenEmpty) Modifier.clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = actionDescription } else Modifier
        )
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            HomeIcon(R.drawable.ic_store, modifier = Modifier.size(32.dp), color = WindowsBlue)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.current_location), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    state.selectedUnit?.name ?: when {
                        state.loading -> stringResource(R.string.loading_locations)
                        state.profile == null -> stringResource(R.string.location_unavailable)
                        else -> stringResource(R.string.no_locations)
                    },
                    fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Text(state.selectedUnit?.code ?: if (state.profile == null) "" else stringResource(R.string.request_access), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (canSwitch || canOpenEmpty) {
                Text(stringResource(if (canSwitch) R.string.change_location_action else R.string.locations), color = WindowsBlue, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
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
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = HomeBorder, focusedBorderColor = WindowsBlue)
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
                            shape = RoundedCornerShape(8.dp), color = if (selected) HomeBlueSurface else Color.White,
                            border = BorderStroke(1.dp, if (selected) Color(0xFF98C6FF) else HomeBorder),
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
internal fun HomeIcon(icon: Int, modifier: Modifier = Modifier, description: String? = null, color: Color = MaterialTheme.colorScheme.onSurface) {
    Icon(painterResource(icon), contentDescription = description, tint = color, modifier = modifier.defaultMinSize(minWidth = 24.dp, minHeight = 24.dp))
}
