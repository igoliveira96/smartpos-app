package com.igorgoulart.smartpos.ui.commerce

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalConfiguration
import com.igorgoulart.smartpos.ui.formatQuantity

import androidx.compose.ui.res.stringResource
import com.igorgoulart.smartpos.ui.UiText
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igorgoulart.smartpos.core.ui.R
import com.igorgoulart.smartpos.data.products.SaleProduct
import com.igorgoulart.smartpos.ui.theme.SmartPOSTheme
import com.igorgoulart.smartpos.ui.theme.WindowsBlue

private val ProductBorder = Color(0xFFCDD2DE)

@Composable
fun CommerceRoot(state: CommerceUiState, model: CommerceViewModel, onCheckout: (() -> Unit)? = null, home: @Composable () -> Unit) {
    val focus = LocalFocusManager.current
    LaunchedEffect(state.page) { focus.clearFocus() }
    BackHandler(enabled = state.page != CommercePage.HOME) { model.back() }
    when (state.page) {
        CommercePage.HOME -> home()
        CommercePage.PRODUCTS, CommercePage.SELECT_PRODUCTS -> ProductsScreen(state, model)
        CommercePage.CREATE_PRODUCT -> ProductFormScreen(state, model)
        CommercePage.DRAFT -> DraftScreen(state, model::back, model::openSelection, model::clearDraft, onCheckout)
    }
}

@Composable
private fun ProductsScreen(state: CommerceUiState, model: CommerceViewModel) {
    val selecting = state.page == CommercePage.SELECT_PRODUCTS
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 20.dp)) {
        PageHeader(if (selecting) stringResource(R.string.select_products) else stringResource(R.string.products), model::back) {
            IconButton(onClick = model::refreshProducts, enabled = !state.loading) { ProductIcon(R.drawable.ic_refresh, description = stringResource(R.string.refresh_products)) }
            IconButton(onClick = model::openCreate, enabled = !state.saving) { ProductIcon(R.drawable.ic_add, description = stringResource(R.string.add_product)) }
        }
        UnitLabel(state)
        OutlinedTextField(
            value = state.query, onValueChange = model::search,
            placeholder = { Text(stringResource(R.string.product_search_hint), fontSize = 14.sp) },
            leadingIcon = { ProductIcon(R.drawable.ic_search) }, singleLine = true,
            shape = RoundedCornerShape(8.dp), colors = productFieldColors(), modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("product-search")
        )
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = WindowsBlue)
        Feedback(state.error, state.notice)
        if (state.error != null) TextButton(onClick = model::refreshProducts, enabled = !state.loading) { Text(stringResource(R.string.refresh_products)) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            if (!state.loading && state.filteredProducts.isEmpty()) {
                item {
                    Text(
                        if (state.products.isEmpty()) stringResource(R.string.products_unavailable) else stringResource(R.string.products_not_found),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
            }
            items(state.filteredProducts, key = { it.id }) { product ->
                ProductCard(product, if (selecting) state.selection[product.id] ?: 0 else null, state.loading) { model.changeQuantity(product.id, it) }
            }
        }
        HorizontalDivider(color = ProductBorder)
        if (selecting) {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                val count = state.selectedLines.sumOf { it.quantity }
                Text(pluralStringResource(R.plurals.items_count, count, count), fontSize = 14.sp)
                Text(money(state.selectionTotal), fontWeight = FontWeight.SemiBold)
            }
            ProductButton(stringResource(R.string.confirm_selection), model::confirmSelection, enabled = !state.loading && state.error == null && state.selectionTotal <= MAX_CENTS)
        } else {
            Text(pluralStringResource(R.plurals.products_count, state.products.size, state.products.size), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
            ProductButton(stringResource(R.string.add_product), model::openCreate)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ProductCard(product: SaleProduct, quantity: Int?, loading: Boolean, onQuantity: (Int) -> Unit) {
    Surface(color = Color.White.copy(alpha = 0.75f), border = BorderStroke(1.dp, ProductBorder), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ProductIcon(R.drawable.ic_product, color = WindowsBlue, modifier = Modifier.size(28.dp))
                Column(Modifier.weight(1f)) {
                    Text(product.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(product.sku, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(money(product.priceCents), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val locale = LocalConfiguration.current.locales[0]
                val stock = product.stock?.let { formatQuantity(it, locale) }
                Text(if (stock == null) stringResource(R.string.stock_unavailable) else stringResource(R.string.stock_quantity, stock), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                if (quantity != null) {
                    IconButton(onClick = { onQuantity(-1) }, enabled = quantity > 0 && !loading) { ProductIcon(R.drawable.ic_minus, description = stringResource(R.string.decrease_product, product.name)) }
                    Text(quantity.toString(), fontWeight = FontWeight.SemiBold, modifier = Modifier.widthIn(min = 20.dp), textAlign = TextAlign.Center)
                    IconButton(onClick = { onQuantity(1) }, enabled = !loading && product.stock?.let { it > quantity.toBigDecimal() } == true) {
                        ProductIcon(R.drawable.ic_add, description = stringResource(R.string.increase_product, product.name), color = if (product.stock?.signum() ?: 0 > 0) WindowsBlue else Color.Gray)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductFormScreen(state: CommerceUiState, model: CommerceViewModel) {
    val editable = !state.saving && !state.formLocked
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 20.dp)) {
        PageHeader(stringResource(R.string.add_product), model::back, backEnabled = !state.saving)
        UnitLabel(state)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (state.formLocked) Text(stringResource(R.string.product_saved_pending), color = WindowsBlue, fontSize = 13.sp)
            ProductField(stringResource(R.string.product_name_required), state.form.name, stringResource(R.string.product_name_hint), editable, Modifier.testTag("product-name")) { model.fieldChanged(ProductField.NAME, it) }
            ProductField(stringResource(R.string.sku_required), state.form.sku, stringResource(R.string.sku_hint), editable, Modifier.testTag("product-sku"), capitalization = KeyboardCapitalization.Characters) { model.fieldChanged(ProductField.SKU, it) }
            ProductField(stringResource(R.string.barcode), state.form.barcode, stringResource(R.string.barcode_hint), editable, Modifier.testTag("product-barcode")) { model.fieldChanged(ProductField.BARCODE, it) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ProductField(stringResource(R.string.sale_price_required), state.form.price, stringResource(R.string.decimal_hint), editable, Modifier.weight(1f).testTag("product-price"), KeyboardType.Decimal) { model.fieldChanged(ProductField.PRICE, it) }
                ProductField(stringResource(R.string.initial_stock), state.form.stock, "0", editable, Modifier.weight(1f).testTag("product-stock"), KeyboardType.Decimal) { model.fieldChanged(ProductField.STOCK, it) }
            }
            ProductField(stringResource(R.string.description), state.form.description, stringResource(R.string.optional), editable, Modifier.testTag("product-description"), singleLine = false) { model.fieldChanged(ProductField.DESCRIPTION, it) }
            Text(stringResource(R.string.required_fields), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Feedback(state.error, null)
        }
        ProductButton(
            if (state.stockUncertain) stringResource(R.string.check_stock) else if (state.formLocked) stringResource(R.string.finish_registration) else stringResource(R.string.save_product),
            model::saveProduct, enabled = state.form.name.isNotBlank() && state.form.sku.isNotBlank() && state.form.price.isNotBlank(), busy = state.saving
        )
        TextButton(onClick = model::back, enabled = !state.saving, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
private fun ProductField(
    label: String, value: String, placeholder: String, enabled: Boolean, modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text, capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    singleLine: Boolean = true, onValue: (String) -> Unit
) {
    Column(modifier) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(value, onValue, enabled = enabled, placeholder = { Text(placeholder, fontSize = 14.sp) }, singleLine = singleLine,
            minLines = if (singleLine) 1 else 2, shape = RoundedCornerShape(8.dp), colors = productFieldColors(), modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = capitalization, keyboardType = keyboardType, imeAction = if (singleLine) ImeAction.Next else ImeAction.Default))
    }
}

@Composable
fun DraftScreen(
    state: CommerceUiState, onBack: () -> Unit, onProducts: () -> Unit,
    onClearDraft: () -> Unit, onContinue: (() -> Unit)? = null
) {
    var confirmClear by remember { mutableStateOf(false) }
    val draft = state.draft
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
        PageHeader(stringResource(R.string.new_sale), onBack) {
            IconButton(onClick = { confirmClear = true }, enabled = draft.hasContent) {
                ProductIcon(R.drawable.ic_trash, description = stringResource(R.string.clear_draft))
            }
        }
        UnitLabel(state)
        OutlinedButton(
            onClick = onProducts,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).height(52.dp)
        ) {
            ProductIcon(R.drawable.ic_product, color = WindowsBlue)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (draft.hasContent) R.string.edit_products else R.string.add_products))
        }
        if (draft.hasContent) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                items(draft.lines, key = { it.product.id }) { line ->
                    DraftProductCard(line)
                }
            }
        } else {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                ProductIcon(R.drawable.ic_product, color = WindowsBlue)
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.select_at_least_one),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        Feedback(state.error, null)
        if (draft.lines.size > 100) {
            Text(stringResource(R.string.sale_product_limit), color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        }
        HorizontalDivider(color = ProductBorder)
        Text(pluralStringResource(R.plurals.items_count, draft.itemCount, draft.itemCount), fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.sale_total), fontSize = 14.sp)
            Text(money(draft.totalCents), fontWeight = FontWeight.Bold, modifier = Modifier.testTag("draft-total"))
        }
        ProductButton(stringResource(R.string.continue_action), { onContinue?.invoke() }, enabled = onContinue != null && draft.canCheckout)
        Text(stringResource(R.string.draft_not_started), fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp))
    }
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false }, title = { Text(stringResource(R.string.clear_draft_question)) }, text = { Text(stringResource(R.string.clear_draft_explanation)) },
        confirmButton = { TextButton(onClick = { onClearDraft(); confirmClear = false }) { Text(stringResource(R.string.clear_draft)) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.keep_draft)) } })
}

@Composable
private fun DraftProductCard(line: DraftLine) {
    Surface(
        color = Color.White.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, ProductBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ProductIcon(R.drawable.ic_product, color = WindowsBlue)
            Column(Modifier.weight(1f)) {
                Text(line.product.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${line.quantity} × ${money(line.product.priceCents)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(money(line.totalCents), fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PageHeader(title: String, onBack: () -> Unit, backEnabled: Boolean = true, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, enabled = backEnabled) { ProductIcon(R.drawable.ic_arrow_back, description = stringResource(R.string.back)) }
        Text(title, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
private fun UnitLabel(state: CommerceUiState) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ProductIcon(R.drawable.ic_store, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(state.unit?.let { "${it.name} · ${it.code}" }.orEmpty(), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ProductButton(text: String, onClick: () -> Unit, enabled: Boolean = true, busy: Boolean = false) {
    Button(onClick = onClick, enabled = enabled && !busy, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().height(52.dp)) {
        if (busy) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
        Text(if (busy) stringResource(R.string.saving) else text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Feedback(error: UiText?, notice: UiText?) {
    val text = error ?: notice ?: return
    Text(text.asString(), color = if (error != null) MaterialTheme.colorScheme.error else WindowsBlue, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
}

@Composable
private fun productFieldColors() = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = ProductBorder, focusedBorderColor = WindowsBlue, unfocusedContainerColor = Color.White.copy(alpha = 0.65f), focusedContainerColor = Color.White)

@Composable
private fun ProductIcon(resource: Int, modifier: Modifier = Modifier, description: String? = null, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Icon(painterResource(resource), contentDescription = description, modifier = modifier.size(24.dp), tint = color)
}

@Preview(widthDp = 360, heightDp = 640, showBackground = true)
@Composable
private fun DraftPreview() {
    SmartPOSTheme { Surface(color = MaterialTheme.colorScheme.background) { DraftScreen(CommerceUiState(), {}, {}, {}) } }
}
