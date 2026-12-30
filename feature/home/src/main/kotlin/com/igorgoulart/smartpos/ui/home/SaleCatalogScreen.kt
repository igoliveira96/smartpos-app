package com.igorgoulart.smartpos.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igorgoulart.smartpos.core.ui.R
import com.igorgoulart.smartpos.data.products.SaleProduct
import com.igorgoulart.smartpos.ui.AuthUiState
import com.igorgoulart.smartpos.ui.UiText
import com.igorgoulart.smartpos.ui.commerce.MAX_CENTS
import com.igorgoulart.smartpos.ui.commerce.SaleDraft
import com.igorgoulart.smartpos.ui.commerce.money
import com.igorgoulart.smartpos.ui.theme.WindowsBlue
import java.math.BigDecimal

data class HomeCatalogUiState(
    val products: List<SaleProduct> = emptyList(),
    val query: String = "",
    val draft: SaleDraft = SaleDraft(),
    val loading: Boolean = false,
    val error: UiText? = null,
    val available: Boolean = false,
    val catalogLoadFailed: Boolean = false
) {
    val canContinue: Boolean get() = available && !loading && !catalogLoadFailed &&
        draft.canCheckout
}

@Composable
internal fun SaleCatalogScreen(
    home: HomeUiState,
    auth: AuthUiState,
    catalog: HomeCatalogUiState,
    onMenu: () -> Unit,
    onSearch: (String) -> Unit,
    onQuantityChange: (String, Int) -> Unit,
    onCheckout: (() -> Unit)?,
    onRefreshCatalog: () -> Unit,
    onRefreshHome: () -> Unit,
    onAssistant: (() -> Unit)?
) {
    val ready = catalog.available && !auth.busy
    val quantities = catalog.draft.lines.associate { it.product.id to it.quantity }
    val gridState = rememberLazyGridState()
    var showAssistant by remember { mutableStateOf(true) }
    LaunchedEffect(gridState, catalog.query) {
        showAssistant = true
        var previous = gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        snapshotFlow {
            Triple(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset, gridState.isScrollInProgress)
        }.collect { (index, offset, scrolling) ->
            val current = index to offset
            if (index == 0 && offset == 0) {
                showAssistant = true
            } else if (scrolling && current != previous) {
                showAssistant = index < previous.first || (index == previous.first && offset < previous.second)
            }
            previous = current
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMenu) {
                HomeIcon(R.drawable.ic_menu, description = stringResource(R.string.open_menu), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(6.dp))
            Text("SmartPOS", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedTextField(
            value = catalog.query, onValueChange = onSearch,
            enabled = ready, singleLine = true,
            placeholder = { Text(stringResource(R.string.home_product_search)) },
            leadingIcon = { HomeIcon(R.drawable.ic_search, color = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingIcon = if (catalog.query.isNotEmpty()) {
                { IconButton(onClick = { onSearch("") }) { HomeIcon(R.drawable.ic_close, description = stringResource(R.string.clear)) } }
            } else null,
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = HomeBorder,
                unfocusedContainerColor = Color.White.copy(alpha = 0.55f),
                focusedContainerColor = Color.White.copy(alpha = 0.75f)
            ),
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp).testTag("home-product-search")
        )
        if (home.loading || home.refreshing || catalog.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        (home.error ?: auth.error)?.let { HomeError(it, onRefreshHome, !home.refreshing && !auth.busy) }
        catalog.error?.let { HomeError(it, onRefreshCatalog, !catalog.loading && ready) }
        if (catalog.products.isEmpty()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!home.loading && !catalog.loading && home.error == null && catalog.error == null) {
                    if (home.selectedUnit == null) {
                        Text(stringResource(R.string.no_location_selected), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (home.profile != null) Text(stringResource(R.string.request_access), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (catalog.available) {
                        Text(stringResource(if (catalog.query.isBlank()) R.string.products_unavailable else R.string.products_not_found), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 136.dp),
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("home-product-grid"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 14.dp)
            ) {
                items(catalog.products, key = { it.id }) { product ->
                    SaleGridCard(product, quantities[product.id] ?: 0, ready && !catalog.loading && !catalog.catalogLoadFailed) { delta ->
                        onQuantityChange(product.id, delta)
                    }
                }
            }
        }
        if (catalog.draft.totalCents > MAX_CENTS) {
            Text(stringResource(R.string.total_limit_exceeded), color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        }
        if (onAssistant != null) {
            Box(Modifier.fillMaxWidth().height(68.dp), contentAlignment = Alignment.TopEnd) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = showAssistant,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut()
                ) {
                    FloatingActionButton(
                        onClick = onAssistant,
                        containerColor = WindowsBlue,
                        contentColor = Color.White,
                        modifier = Modifier.testTag("home-assistant")
                    ) {
                        Icon(painterResource(R.drawable.ic_sparkle), contentDescription = stringResource(R.string.assistant_title))
                    }
                }
            }
        }
        HorizontalDivider(color = HomeBorder)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val count = catalog.draft.itemCount
            Text(if (count == 0) stringResource(R.string.zero_items_count) else pluralStringResource(R.plurals.items_count, count, count),
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
            Text(if (catalog.draft.totalCents > MAX_CENTS) "—" else money(catalog.draft.totalCents), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("home-sale-total"))
        }
        Button(
            onClick = { onCheckout?.invoke() }, enabled = ready && catalog.canContinue && onCheckout != null,
            colors = ButtonDefaults.buttonColors(disabledContainerColor = Color(0xFFB7BECB), disabledContentColor = Color.White),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).heightIn(min = 52.dp)
        ) { Text(stringResource(R.string.continue_action), fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SaleGridCard(product: SaleProduct, quantity: Int, enabled: Boolean, onQuantity: (Int) -> Unit) {
    val selected = quantity > 0
    val canAdd = enabled && quantity < 999_999 && product.stock?.let { it >= BigDecimal(quantity + 1) } == true
    Surface(
        color = if (selected) HomeBlueSurface else Color.White.copy(alpha = 0.8f),
        border = BorderStroke(1.dp, if (selected) WindowsBlue else HomeBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp).testTag("sale-product-${product.id}")
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(product.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, minLines = 1, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.Center,
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(money(product.priceCents), color = WindowsBlue, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                if (selected) {
                    Surface(color = Color.White, shape = CircleShape, border = BorderStroke(1.dp, HomeBorder)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onQuantity(-1) }, enabled = enabled, modifier = Modifier.size(32.dp)) {
                                HomeIcon(R.drawable.ic_minus, description = stringResource(R.string.decrease_product, product.name), color = if (enabled) WindowsBlue else Color.Gray, modifier = Modifier.size(16.dp))
                            }
                            Text(quantity.toString(), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            IconButton(onClick = { onQuantity(1) }, enabled = canAdd, modifier = Modifier.size(32.dp)) {
                                HomeIcon(R.drawable.ic_add, description = stringResource(R.string.increase_product, product.name), color = if (canAdd) WindowsBlue else Color.Gray, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                } else {
                    IconButton(onClick = { onQuantity(1) }, enabled = canAdd, modifier = Modifier.size(40.dp)) {
                        Box(Modifier.size(28.dp).background(if (canAdd) WindowsBlue else Color(0xFFB7BECB), CircleShape), contentAlignment = Alignment.Center) {
                            HomeIcon(R.drawable.ic_add, description = stringResource(R.string.increase_product, product.name), color = Color.White, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeError(message: UiText, onRetry: () -> Unit, enabled: Boolean) {
    Surface(color = Color(0xFFFFEDEA), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(message.asString(), color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            TextButton(onClick = onRetry, enabled = enabled) { Text(stringResource(R.string.retry)) }
        }
    }
}
