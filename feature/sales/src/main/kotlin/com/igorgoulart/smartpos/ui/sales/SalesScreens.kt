package com.igorgoulart.smartpos.ui.sales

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import com.igorgoulart.smartpos.ui.formatMoney
import com.igorgoulart.smartpos.ui.formatQuantity
import com.igorgoulart.smartpos.ui.formatDate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igorgoulart.smartpos.core.ui.R
import com.igorgoulart.smartpos.data.sales.*
import com.igorgoulart.smartpos.ui.theme.WindowsBlue
import java.math.BigDecimal

private val SaleBorder = Color(0xFFCDD2DE)

@Composable
fun SalesRoot(state: SalesUiState, model: SalesViewModel, onNewSale: () -> Unit) {
    BackHandler { model.back() }
    val focus = LocalFocusManager.current
    LaunchedEffect(state.page) { focus.clearFocus() }
    when (state.page) {
        SalesPage.REVIEW -> ReviewScreen(state, model)
        SalesPage.METHODS -> MethodsScreen(state, model)
        SalesPage.PAYMENT -> PaymentScreen(state, model)
        SalesPage.FAILURE -> FailureScreen(state, model)
        SalesPage.HISTORY -> HistoryScreen(state, model)
        SalesPage.DETAIL, SalesPage.RESULT -> SaleDetailScreen(state, model, onNewSale)
        SalesPage.CLOSED -> Unit
    }
}

@Composable
private fun SalesFrame(state: SalesUiState, title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, enabled = !state.busy) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back)) }
            Text(title, fontWeight = FontWeight.Bold, fontSize = 21.sp, modifier = Modifier.weight(1f))
        }
        Text(state.unit?.let { "${it.name} · ${it.code}" }.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = WindowsBlue)
        content()
    }
}

@Composable
private fun ReviewScreen(s: SalesUiState, m: SalesViewModel) {
    SalesFrame(s, stringResource(R.string.review_sale), m::back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.check_products), fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            s.lines.forEach { line ->
                SaleCard {
                    Text(line.name, fontWeight = FontWeight.SemiBold)
                    SaleAmount("${quantity(line.quantity)} × ${saleMoney(line.price)}", line.total)
                }
            }
            OutlinedTextField(s.discount, m::discount, enabled = !s.busy && !s.creationLocked, label = { Text(stringResource(R.string.sale_discount)) }, prefix = { Text("R$ ") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().testTag("sale-discount"))
            SaleAmount(stringResource(R.string.subtotal), s.subtotal)
            SaleAmount(stringResource(R.string.estimated_total), s.reviewTotal, true)
            Text(stringResource(R.string.server_price_note), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SaleError(s.error)
            if (s.creationLocked) Text(stringResource(R.string.creation_retry_note), fontSize = 13.sp, color = WindowsBlue)
        }
        SaleButton(if (s.creationLocked) stringResource(R.string.check_sale_creation) else stringResource(R.string.create_sale_payment), m::createSale,
            enabled = s.draftSupported && s.lines.isNotEmpty() && s.lines.size <= 100 && s.discountAmount != null && s.reviewTotal.signum() >= 0, busy = s.busy)
        TextButton(onClick = m::back, enabled = !s.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(if (s.creationLocked) stringResource(R.string.back_to_draft) else stringResource(R.string.edit_products)) }
    }
}

@Composable
private fun MethodsScreen(s: SalesUiState, m: SalesViewModel) {
    val sale = s.sale ?: return
    SalesFrame(s, stringResource(R.string.payment), m::back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TotalHeader(stringResource(R.string.sale_amount), sale.sale.total)
            StatusLabel(sale.sale.status)
            Text(stringResource(R.string.choose_payment_method), fontWeight = FontWeight.SemiBold)
            SaleError(s.error)
            if (sale.sale.total.signum() == 0) {
                Text(stringResource(R.string.zero_total_note))
                SaleButton(stringResource(R.string.complete_without_payment), m::completeSale, busy = s.busy)
            } else {
                s.methods.filter { it.active }.forEach { method ->
                    Surface(onClick = { m.chooseMethod(method.id) }, enabled = !s.busy, border = BorderStroke(1.dp, SaleBorder), color = Color.White.copy(alpha = 0.8f), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(painterResource(if (method.isCash) R.drawable.ic_wallet else R.drawable.ic_receipt), null, tint = WindowsBlue)
                            Column(Modifier.weight(1f)) { Text(method.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp); Text(method.code, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Text("›", fontSize = 24.sp, color = WindowsBlue)
                        }
                    }
                }
                if (!s.busy && s.methods.none { it.active }) Text(stringResource(R.string.no_payment_methods))
            }
            TextButton(onClick = m::refreshMethods, enabled = !s.busy) { Text(stringResource(R.string.refresh_payment_methods)) }
            Text(stringResource(R.string.payment_confirmation_note), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedButton(onClick = m::back, enabled = !s.busy, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) { Text(stringResource(R.string.view_sale_summary)) }
    }
}

@Composable
private fun PaymentScreen(s: SalesUiState, m: SalesViewModel) {
    val sale = s.sale ?: return
    val method = s.selectedMethod ?: return
    var confirmed by remember(sale.sale.id, method.id) { mutableStateOf(false) }
    SalesFrame(s, method.name, m::back) {
        TotalHeader(stringResource(R.string.sale_amount), sale.sale.total)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            SaleCard {
                Text(if (method.isCash) stringResource(R.string.receive_cash) else stringResource(R.string.awaiting_confirmation), fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
                if (method.isCash) {
                    OutlinedTextField(s.received, m::received, enabled = !s.busy, label = { Text(stringResource(R.string.received_amount)) }, prefix = { Text("R$ ") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth().testTag("cash-received"), shape = RoundedCornerShape(8.dp))
                    SaleAmount(stringResource(R.string.change), s.change?.max(BigDecimal.ZERO) ?: BigDecimal.ZERO, true)
                } else {
                    val instruction = when {
                        method.normalizedCode.contains("PIX") -> stringResource(R.string.pix_instruction)
                        method.normalizedCode.contains("CREDIT") || method.normalizedCode.contains("CREDITO") -> stringResource(R.string.credit_instruction)
                        method.normalizedCode.contains("DEBIT") -> stringResource(R.string.debit_instruction)
                        else -> stringResource(R.string.other_payment_instruction, method.name)
                    }
                    Text(instruction, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = confirmed, onCheckedChange = { confirmed = it }, enabled = !s.busy, modifier = Modifier.testTag("payment-confirmed"))
                        Text(stringResource(R.string.receipt_confirmed), modifier = Modifier.weight(1f))
                    }
                }
            }
            SaleError(s.error)
        }
        SaleButton(stringResource(R.string.record_payment), m::completeSale, enabled = if (method.isCash) s.change?.signum()?.let { it >= 0 } == true else confirmed, busy = s.busy)
        TextButton(onClick = m::back, enabled = !s.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.choose_another_method)) }
    }
}

@Composable
private fun FailureScreen(s: SalesUiState, m: SalesViewModel) {
    SalesFrame(s, stringResource(R.string.check_operation), m::back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(color = Color(0xFFFFEDEA), shape = RoundedCornerShape(24.dp)) { Text("!", color = MaterialTheme.colorScheme.error, fontSize = 44.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 30.dp, vertical = 12.dp)) }
            Text(if (s.uncertain) stringResource(R.string.result_unconfirmed) else stringResource(R.string.unable_complete), fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            s.sale?.let { TotalHeader(stringResource(R.string.sale_amount), it.sale.total) }
            SaleError(s.error)
            Text(if (s.uncertain) stringResource(R.string.uncertain_operation_note) else stringResource(R.string.retry_operation_note), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        SaleButton(stringResource(R.string.check_and_retry), m::retryOperation, enabled = s.operation != null, busy = s.busy)
        if (s.operation == SaleOperation.COMPLETE) TextButton(onClick = m::chooseAnotherMethod, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.check_another_method)) }
        TextButton(onClick = m::back, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.view_sale_summary)) }
    }
}

@Composable
private fun HistoryScreen(s: SalesUiState, m: SalesViewModel) {
    SalesFrame(s, stringResource(R.string.sales_history), m::close) {
        if (s.operation != null) TextButton(onClick = m::showRecovery, enabled = !s.busy) { Text(stringResource(R.string.check_pending_operation)) }
        SaleError(s.error)
        TextButton(onClick = { m.loadHistory(true) }, enabled = !s.busy) { Text(stringResource(R.string.refresh_sales)) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!s.busy && s.history.isEmpty()) item { Text(stringResource(R.string.no_sales), modifier = Modifier.padding(vertical = 24.dp)) }
            items(s.history, key = { it.id }) { sale ->
                Surface(onClick = { m.openDetail(sale.id) }, enabled = !s.busy, color = Color.White.copy(alpha = 0.8f), border = BorderStroke(1.dp, SaleBorder), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SaleAmount(stringResource(R.string.sale_number, sale.id.take(8)), sale.total, true)
                        Text(saleDate(sale.createdAt), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        StatusLabel(sale.status)
                    }
                }
            }
            if (s.hasMore) item { TextButton(onClick = { m.loadHistory() }, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.load_more_sales)) } }
        }
    }
}

@Composable
private fun SaleDetailScreen(s: SalesUiState, m: SalesViewModel, onNewSale: () -> Unit) {
    val context = LocalContext.current
    var reversing by remember { mutableStateOf<SaleOperation?>(null) }
    var reason by remember { mutableStateOf("") }
    var printError by remember { mutableStateOf<UiText?>(null) }
    val sale = s.sale
    val success = s.page == SalesPage.RESULT && sale?.sale?.status == "COMPLETED"
    SalesFrame(s, if (success) stringResource(R.string.sale_completed) else stringResource(R.string.sale_summary), m::back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (success) {
                Text("✓", color = Color(0xFF16844B), fontSize = 52.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.payment_recorded), fontWeight = FontWeight.Bold, fontSize = 23.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            SaleError(s.error ?: printError)
            if (sale != null) {
                TotalHeader(stringResource(R.string.sale_total), sale.sale.total)
                StatusLabel(sale.sale.status)
                Text(stringResource(R.string.sale_number, sale.sale.id), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(saleDate(sale.sale.createdAt), fontSize = 13.sp)
                sale.items.forEach { item ->
                    SaleCard {
                        Text(item.productName, fontWeight = FontWeight.SemiBold)
                        Text(item.productSku, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SaleAmount("${quantity(item.quantity)} × ${saleMoney(item.unitPrice)}", item.total)
                        if (item.discount.signum() > 0) SaleAmount(stringResource(R.string.item_discount), item.discount)
                    }
                }
                SaleAmount(stringResource(R.string.subtotal), sale.sale.subtotal)
                SaleAmount(stringResource(R.string.discounts), sale.sale.discount)
                SaleAmount(stringResource(R.string.total), sale.sale.total, true)
                sale.payments.forEach { payment ->
                    SaleCard {
                        val method = s.methods.firstOrNull { it.id == payment.paymentMethodId }
                        SaleAmount(method?.name ?: stringResource(R.string.payment_recorded), payment.amount, true)
                        if (method == null) Text(stringResource(R.string.payment_method_id, payment.paymentMethodId), fontSize = 12.sp)
                        payment.receivedAmount?.let { SaleAmount(stringResource(R.string.received), it) }
                        payment.change?.let { SaleAmount(stringResource(R.string.change), it) }
                    }
                }
                sale.sale.cancellationReason?.let { Text(stringResource(R.string.cancellation_reason, it), fontSize = 13.sp) }
                if (s.operation != null) SaleButton(stringResource(R.string.check_pending_operation), m::showRecovery, busy = s.busy)
                else if (sale.sale.status == "PENDING") SaleButton(stringResource(R.string.continue_payment), m::resumePayment, busy = s.busy)
                if (s.operation == null && sale.sale.status in setOf("PENDING", "COMPLETED")) {
                    TextButton(onClick = { reversing = SaleOperation.CANCEL; reason = "" }, enabled = !s.busy) { Text(stringResource(R.string.cancel_sale), color = MaterialTheme.colorScheme.error) }
                    if (sale.sale.status == "COMPLETED") TextButton(onClick = { reversing = SaleOperation.REFUND; reason = "" }, enabled = !s.busy) { Text(stringResource(R.string.record_refund), color = MaterialTheme.colorScheme.error) }
                }
            }
            TextButton(onClick = m::refreshSale, enabled = !s.busy) { Text(stringResource(R.string.check_sale)) }
        }
        if (sale?.sale?.status == "COMPLETED") {
            OutlinedButton(onClick = {
                runCatching { printSale(context, sale, s.unit?.name.orEmpty(), s.methods) }.onFailure { printError = UiText(R.string.printing_unavailable) }
            }, enabled = !s.busy, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(bottom = 8.dp)) { Text(stringResource(R.string.print_receipt)) }
        }
        if (sale?.sale?.status in setOf("COMPLETED", "CANCELED", "REFUNDED") && s.operation == null) {
            SaleButton(stringResource(R.string.new_sale), { m.newSale(); onNewSale() }, busy = s.busy)
        }
        TextButton(onClick = m::openHistory, enabled = !s.busy, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) { Text(stringResource(R.string.sales_history)) }
    }
    reversing?.let { operation ->
        AlertDialog(onDismissRequest = { reversing = null }, title = { Text(if (operation == SaleOperation.REFUND) stringResource(R.string.record_refund_question) else stringResource(R.string.cancel_sale_question)) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (sale?.sale?.status == "COMPLETED") stringResource(R.string.reversal_stock_note) else stringResource(R.string.cancel_pending_note))
                OutlinedTextField(reason, { if (it.length <= 400) reason = it }, label = { Text(stringResource(R.string.reason)) }, minLines = 2, modifier = Modifier.testTag("reversal-reason"))
            } },
            confirmButton = { TextButton(onClick = { m.reverse(operation == SaleOperation.REFUND, reason); reversing = null }, enabled = reason.isNotBlank()) { Text(stringResource(R.string.confirm)) } },
            dismissButton = { TextButton(onClick = { reversing = null }) { Text(stringResource(R.string.back)) } })
    }
}

@Composable
private fun TotalHeader(label: String, total: BigDecimal) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(saleMoney(total), fontSize = if (total > BigDecimal("999999.99")) 28.sp else 36.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("sale-total"))
    }
}

@Composable
private fun SaleCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(color = Color.White.copy(alpha = 0.8f), border = BorderStroke(1.dp, SaleBorder), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun SaleAmount(label: String, amount: BigDecimal, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), fontSize = 14.sp)
        Text(saleMoney(amount), fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun StatusLabel(status: String) {
    val color = when (status) { "COMPLETED" -> Color(0xFF16844B); "CANCELED", "REFUNDED" -> MaterialTheme.colorScheme.error; else -> WindowsBlue }
    Surface(color = color.copy(alpha = 0.09f), shape = RoundedCornerShape(6.dp)) { Text(saleStatus(status).asString(), color = color, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) }
}

@Composable
private fun SaleError(message: UiText?) {
    if (message != null) Text(message.asString(), color = MaterialTheme.colorScheme.error, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
}

@Composable
private fun SaleButton(label: String, action: () -> Unit, enabled: Boolean = true, busy: Boolean = false) {
    Button(onClick = action, enabled = enabled && !busy, shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        if (busy) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
        Text(if (busy) stringResource(R.string.please_wait) else label, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
fun saleMoney(value: BigDecimal): String = formatMoney(value, LocalConfiguration.current.locales[0])
@Composable
fun quantity(value: BigDecimal): String = formatQuantity(value, LocalConfiguration.current.locales[0])
fun saleStatus(value: String): UiText = when (value) { "PENDING" -> UiText(R.string.status_pending); "COMPLETED" -> UiText(R.string.status_completed); "CANCELED" -> UiText(R.string.status_canceled); "REFUNDED" -> UiText(R.string.status_refunded); else -> UiText(R.string.status_unavailable) }
@Composable
fun saleDate(value: String): String = formatDate(value, LocalConfiguration.current.locales[0])
