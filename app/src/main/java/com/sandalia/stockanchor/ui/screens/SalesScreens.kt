package com.sandalia.stockanchor.ui.screens

import androidx.annotation.StringRes
import com.sandalia.stockanchor.R
import androidx.compose.ui.text.style.TextOverflow
import com.sandalia.stockanchor.ui.components.FormField
import com.sandalia.stockanchor.util.FieldLimit
import com.sandalia.stockanchor.util.str
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.sandalia.stockanchor.data.local.SaleStatus
import com.sandalia.stockanchor.domain.Perm
import com.sandalia.stockanchor.ui.components.AppCard
import com.sandalia.stockanchor.ui.components.BannerAd
import com.sandalia.stockanchor.ui.components.EmptyState
import com.sandalia.stockanchor.ui.components.KeyValue
import com.sandalia.stockanchor.ui.components.LocalContainer
import com.sandalia.stockanchor.ui.components.LocalOpenPaywall
import com.sandalia.stockanchor.ui.components.PremiumChip
import com.sandalia.stockanchor.ui.components.ScreenScaffold
import com.sandalia.stockanchor.ui.components.SearchField
import com.sandalia.stockanchor.ui.components.rememberRunner
import com.sandalia.stockanchor.ui.navigation.Routes
import com.sandalia.stockanchor.ui.theme.Coral
import com.sandalia.stockanchor.ui.theme.Navy
import com.sandalia.stockanchor.ui.theme.Teal
import com.sandalia.stockanchor.util.Dates
import com.sandalia.stockanchor.util.Fmt
import com.sandalia.stockanchor.util.Money
import com.sandalia.stockanchor.util.PaymentStatus
import com.sandalia.stockanchor.data.local.SalePaymentEntity
import com.sandalia.stockanchor.domain.PaymentDraft
import com.sandalia.stockanchor.domain.summary
import com.sandalia.stockanchor.domain.toDraft
import com.sandalia.stockanchor.ui.components.ConfirmDialog
import com.sandalia.stockanchor.ui.components.PaymentDialog
import com.sandalia.stockanchor.ui.components.PaymentStatusChip
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.IconButton
import com.sandalia.stockanchor.util.InvoicePdf
import com.sandalia.stockanchor.util.ShareIntents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

private enum class SaleRange(@StringRes val labelRes: Int) {
    TODAY(R.string.today), WEEK(R.string.s_7_days), MONTH(R.string.this_month), YEAR(R.string.this_year), ALL(R.string.all);

    val label: String get() = str(labelRes)
}

@Composable
fun SalesScreen(nav: NavHostController) {
    val container = LocalContainer.current
    val session by container.session.state.collectAsStateWithLifecycle()
    val openPaywall = LocalOpenPaywall.current
    val premium = session.premiumActive
    var query by rememberSaveable { mutableStateOf("") }
    var range by rememberSaveable { mutableStateOf(SaleRange.MONTH) }
    var paymentFilter by rememberSaveable { mutableStateOf<String?>(null) }

    // Basic: the last 30 days, no filters. Premium: full sales management.
    val (from, to) = if (!premium) Dates.startOfDay(LocalDate.now().minusDays(30)) to Long.MAX_VALUE else when (range) {
        SaleRange.TODAY -> Dates.startOfDay() to Long.MAX_VALUE
        SaleRange.WEEK -> Dates.startOfDay(LocalDate.now().minusDays(6)) to Long.MAX_VALUE
        SaleRange.MONTH -> Dates.startOfDay(LocalDate.now().withDayOfMonth(1)) to Long.MAX_VALUE
        SaleRange.YEAR -> Dates.startOfDay(LocalDate.now().withDayOfYear(1)) to Long.MAX_VALUE
        SaleRange.ALL -> 0L to Long.MAX_VALUE
    }
    val q = if (premium) query else ""
    val sales by remember(q, from, to, paymentFilter) { container.repo.sales(q, from, to, if (premium) 1000 else 100, paymentFilter) }
        .collectAsStateWithLifecycle(emptyList())
    val completed = sales.filter { it.status == SaleStatus.COMPLETED }

    ScreenScaffold(str(R.string.sales), subtitle = str(R.string.x_sales_x, completed.size, Fmt.money(session.currency, completed.sumOf { it.total }))) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (premium) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SearchField(query, { query = it }, str(R.string.customer_phone_or_invoice_no))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SaleRange.entries.forEach { r -> FilterChip(range == r, onClick = { range = r }, label = { Text(r.label) }) }
                    }
                }
            } else {
                AppCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), onClick = openPaywall) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(str(R.string.showing_the_last_30_days_search),
                            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.width(8.dp)); PremiumChip()
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            // Paid / partly paid / due: who still owes money
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to R.string.any_payment, PaymentStatus.PAID to R.string.pay_status_paid, PaymentStatus.PARTIAL to R.string.pay_status_partial,
                    PaymentStatus.DUE to R.string.pay_status_due).forEach { (value, label) ->
                    FilterChip(paymentFilter == value, onClick = { paymentFilter = value }, label = { Text(str(label)) })
                }
            }
            if (sales.isEmpty()) {
                EmptyState(Icons.Filled.PointOfSale, str(R.string.no_sales), str(R.string.completed_sales_and_their_invoices_appear), action = {
                    if (session.can(Perm.SALES_CREATE)) Button(onClick = { nav.navigate(Routes.SELL) }) { Text(str(R.string.new_sale)) }
                })
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sales, key = { it.id }) { s ->
                        val cancelled = s.status == SaleStatus.CANCELLED
                        AppCard(Modifier.fillMaxWidth(), onClick = { nav.navigate(Routes.invoice(s.id)) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.customerName.ifBlank { str(R.string.walk_in_customer) }, style = MaterialTheme.typography.titleSmall)
                                    Text("${s.invoiceNo} · ${Fmt.dateTime(s.date)}", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(Fmt.money(session.currency, s.total), fontWeight = FontWeight.Bold,
                                        textDecoration = if (cancelled) TextDecoration.LineThrough else null)
                                    PaymentStatusChip(s)
                                    if (!cancelled && s.amountDue > 0) Text(str(R.string.due_x, Fmt.money(session.currency, Money.fromMinor(s.amountDue))),
                                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    item { BannerAd(Modifier.padding(top = 8.dp)) }
                }
            }
        }
    }
}

/* ============================================================ Invoice */

@Composable
fun InvoiceScreen(saleId: Long, onBack: () -> Unit) {
    val container = LocalContainer.current
    val session by container.session.state.collectAsStateWithLifecycle()
    val sale by remember(saleId) { container.repo.sale(saleId) }.collectAsStateWithLifecycle(null)
    val items by remember(saleId) { container.repo.saleItems(saleId) }.collectAsStateWithLifecycle(emptyList())
    val warehouses by container.repo.warehouses().collectAsStateWithLifecycle(emptyList())
    val context = LocalContext.current
    val runner = rememberRunner()
    val openPaywall = LocalOpenPaywall.current
    var cancelling by remember { mutableStateOf(false) }
    val payments by remember(saleId) { container.repo.payments(saleId) }.collectAsStateWithLifecycle(emptyList())
    var addingPayment by remember { mutableStateOf(false) }
    var editingPayment by remember { mutableStateOf<SalePaymentEntity?>(null) }
    var removingPayment by remember { mutableStateOf<SalePaymentEntity?>(null) }
    // Cloud payments need sales.manage (checked by the server too); a Basic install's owner can always.
    val canManagePayments = session.can(Perm.SALES_MANAGE) && (!session.isCloud || session.premiumActive)

    val s = sale
    ScreenScaffold(str(R.string.invoice), subtitle = s?.invoiceNo, onBack = onBack, busy = runner.busy) { pad ->
        if (s == null) return@ScreenScaffold
        val cancelled = s.status == SaleStatus.CANCELLED
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                    Column {
                        Box(Modifier.fillMaxWidth().background(Navy).padding(20.dp)) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(session.companyName, color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(str(R.string.label_invoice), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                                }
                                Text(s.invoiceNo, color = Color(0xFFB8C7D9), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(4.dp).background(Teal))
                        Column(Modifier.padding(20.dp)) {
                            Row {
                                Column(Modifier.weight(1f)) {
                                    Text(str(R.string.billed_to), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(s.customerName.ifBlank { str(R.string.walk_in_customer) }, style = MaterialTheme.typography.titleMedium)
                                    s.customerPhone?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(str(R.string.label_date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(Fmt.date(s.date), style = MaterialTheme.typography.bodyMedium)
                                    Text(Fmt.time(s.date), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            PaymentStatusChip(s)
                            Spacer(Modifier.height(16.dp))
                            items.forEach { i ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                    Column(Modifier.weight(1f)) {
                                        Text(i.productName, fontWeight = FontWeight.Medium)
                                        Text("${Fmt.qty(i.quantity)} × ${Fmt.money(session.currency, i.unitPrice)}",
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(Fmt.money(session.currency, i.quantity * i.unitPrice), fontWeight = FontWeight.SemiBold)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            Spacer(Modifier.height(8.dp))
                            KeyValue(str(R.string.subtotal), Fmt.money(session.currency, s.subtotal))
                            if (s.discount > 0) KeyValue(str(R.string.discount), "-" + Fmt.money(session.currency, s.discount))
                            KeyValue(str(R.string.total), Fmt.money(session.currency, s.total), strong = true)
                            KeyValue(str(R.string.paid), Fmt.money(session.currency, Money.fromMinor(s.amountPaid)))
                            if (!cancelled) KeyValue(str(R.string.due), Fmt.money(session.currency, Money.fromMinor(s.amountDue)), strong = s.amountDue > 0,
                                valueColor = if (s.amountDue > 0) MaterialTheme.colorScheme.error else null)
                            if (session.can(Perm.REPORTS_VIEW)) KeyValue(str(R.string.profit), Fmt.money(session.currency, s.total - s.totalCost),
                                valueColor = MaterialTheme.colorScheme.secondary)
                            warehouses.firstOrNull { it.id == s.warehouseId }?.let { KeyValue(str(R.string.warehouse), it.name) }
                            s.note?.let { Spacer(Modifier.height(6.dp)); Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(str(R.string.payments), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        if (!cancelled && canManagePayments && s.amountDue > 0) TextButton(onClick = { addingPayment = true }) {
                            Icon(Icons.Filled.Add, null); Spacer(Modifier.width(4.dp)); Text(str(R.string.record_payment))
                        }
                    }
                    if (payments.isEmpty()) Text(str(R.string.no_payments_yet), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    payments.forEach { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.summary(), style = MaterialTheme.typography.bodyMedium)
                                Text(listOfNotNull(Fmt.dateTime(p.paidAt), p.userName, p.note).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(Fmt.money(session.currency, Money.fromMinor(p.amount)), fontWeight = FontWeight.SemiBold)
                            if (!cancelled && canManagePayments) {
                                IconButton(onClick = { editingPayment = p }) { Icon(Icons.Filled.Edit, str(R.string.edit)) }
                                IconButton(onClick = { removingPayment = p }) { Icon(Icons.Filled.Delete, str(R.string.remove), tint = MaterialTheme.colorScheme.error) }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val text = InvoicePdf.asText(s, items, session.companyName, session.currency, payments)
                        if (!ShareIntents.shareText(context, text, str(R.string.invoice_x, s.invoiceNo))) runner.toast(str(R.string.no_app_available_to_share_with))
                    }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Icon(Icons.Filled.Share, null); Spacer(Modifier.width(6.dp)); Text(str(R.string.share))
                    }
                    Button(onClick = {
                        if (!session.premiumActive) openPaywall() else runner.run {
                            val file = withContext(Dispatchers.IO) {
                                InvoicePdf.create(context, s, items, session.companyName, session.currency,
                                    warehouses.firstOrNull { it.id == s.warehouseId }?.name, payments)
                            }
                            // Open in a PDF viewer; fall back to sending it when no viewer is installed.
                            if (!InvoicePdf.open(context, file) && !InvoicePdf.share(context, file, str(R.string.invoice_x, s.invoiceNo))) {
                                runner.toast(str(R.string.no_app_available_to_open_or))
                            }
                        }
                    }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Icon(Icons.Filled.PictureAsPdf, null); Spacer(Modifier.width(6.dp)); Text("PDF")
                        if (!session.premiumActive) { Spacer(Modifier.width(6.dp)); PremiumChip() }
                    }
                }
            }
            if (!cancelled && session.premiumActive && session.can(Perm.SALES_MANAGE)) item {
                TextButton(onClick = { cancelling = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Block, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(6.dp))
                    Text(str(R.string.cancel_sale_return_stock), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    val current = sale
    if (addingPayment && current != null) PaymentDialog(
        str(R.string.record_payment), PaymentDraft(amountText = Money.plain(current.amountDue)), current.amountDue, session.currency, runner.busy,
        onSave = { d -> runner.run(str(R.string.payment_recorded), onDone = { addingPayment = false }) { container.repo.addPayment(saleId, d) } },
        onDismiss = { addingPayment = false },
    )
    editingPayment?.let { p ->
        if (current != null) PaymentDialog(
            str(R.string.edit_payment), p.toDraft(), current.amountDue + p.amount, session.currency, runner.busy,
            onSave = { d -> runner.run(str(R.string.payment_updated), onDone = { editingPayment = null }) { container.repo.updatePayment(p, d) } },
            onDismiss = { editingPayment = null },
        )
    }
    removingPayment?.let { p ->
        ConfirmDialog(str(R.string.remove_payment), str(R.string.remove_payment_message), confirmLabel = str(R.string.remove),
            onConfirm = { runner.run(str(R.string.payment_removed)) { container.repo.deletePayment(p) } }, onDismiss = { removingPayment = null })
    }

    if (cancelling) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cancelling = false },
            icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, null) },
            title = { Text(str(R.string.cancel_this_sale)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(str(R.string.all_items_go_back_into_stock))
                    FormField(reason, { reason = it }, str(R.string.reason), singleLine = true, maxLength = FieldLimit.SHORT_NOTE)
                }
            },
            confirmButton = {
                TextButton(onClick = { cancelling = false; runner.run(str(R.string.sale_cancelled)) { container.repo.cancelSale(saleId, reason) } }) {
                    Text(str(R.string.cancel_sale), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { cancelling = false }) { Text(str(R.string.keep)) } },
        )
    }
}
