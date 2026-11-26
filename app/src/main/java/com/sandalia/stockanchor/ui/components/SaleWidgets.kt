package com.sandalia.stockanchor.ui.components

import com.sandalia.stockanchor.R
import com.sandalia.stockanchor.util.str
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sandalia.stockanchor.data.local.CustomerEntity
import com.sandalia.stockanchor.data.local.SaleEntity
import com.sandalia.stockanchor.data.local.SalePaymentEntity
import com.sandalia.stockanchor.data.local.SaleStatus
import com.sandalia.stockanchor.domain.PaymentDraft
import com.sandalia.stockanchor.domain.PaymentField
import com.sandalia.stockanchor.domain.PaymentMethod
import com.sandalia.stockanchor.domain.chequeStatusLabel
import com.sandalia.stockanchor.util.Fmt
import com.sandalia.stockanchor.util.Money
import com.sandalia.stockanchor.util.PaymentStatus
import com.sandalia.stockanchor.util.FieldLimit
import com.sandalia.stockanchor.util.Validate

/* ============================================================ Customer (optional on a sale) */

/**
 * Shows the chosen customer, or "Walk-in customer". Tapping opens a searchable list; a new customer is added in a
 * dialog on top, so the cart and everything else on the sale screen stays as it is.
 */
@Composable
fun CustomerPicker(customer: CustomerEntity?, onPick: (CustomerEntity?) -> Unit, canAdd: Boolean, modifier: Modifier = Modifier, locked: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    val openPaywall = LocalOpenPaywall.current
    // Basic: every sale goes to the walk-in customer; choosing customers is part of Premium.
    OutlinedCard(onClick = { if (locked) openPaywall() else open = true }, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Person, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(if (locked) str(R.string.customer) else str(R.string.customer_optional), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(customer?.takeUnless { locked }?.name ?: str(R.string.walk_in_customer), style = MaterialTheme.typography.bodyLarge)
                customer?.takeUnless { locked }?.phone?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (locked) PremiumChip()
            else if (customer != null) IconButton(onClick = { onPick(null) }) { Icon(Icons.Filled.Close, str(R.string.walk_in_customer)) }
        }
    }
    if (open) CustomerSearchDialog(canAdd, onPick = { onPick(it); open = false }, onDismiss = { open = false })
}

@Composable
private fun CustomerSearchDialog(canAdd: Boolean, onPick: (CustomerEntity) -> Unit, onDismiss: () -> Unit) {
    val container = LocalContainer.current
    var query by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    val customers by remember(query) { container.repo.customers(query) }.collectAsStateWithLifecycle(emptyList())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.choose_customer)) },
        text = {
            Column {
                SearchField(query, { query = it }, str(R.string.search_name_or_phone))
                LazyColumn(Modifier.heightIn(max = 320.dp).padding(top = 8.dp)) {
                    if (customers.isEmpty()) item {
                        Text(str(R.string.no_customers_found), Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(customers, key = { it.id }) { c ->
                        Column(Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = 10.dp)) {
                            Text(c.name, style = MaterialTheme.typography.bodyLarge)
                            c.phone?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            if (canAdd) TextButton(onClick = { adding = true }) {
                Icon(Icons.Filled.PersonAdd, null); Spacer(Modifier.width(6.dp)); Text(str(R.string.new_customer))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
    )
    if (adding) NewCustomerDialog(initialName = query, onSaved = { adding = false; onPick(it) }, onDismiss = { adding = false })
}

/** Adds a customer and hands it back, e.g. to the sale being made. */
@Composable
fun NewCustomerDialog(initialName: String = "", onSaved: (CustomerEntity) -> Unit, onDismiss: () -> Unit) {
    val container = LocalContainer.current
    val runner = rememberRunner()
    var name by remember { mutableStateOf(initialName.takeIf { it.none(Char::isDigit) }.orEmpty()) }
    var phone by remember { mutableStateOf(initialName.takeIf { it.any(Char::isDigit) }.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.new_customer)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FormField(name, { name = it }, str(R.string.name_2), Modifier.fillMaxWidth(), singleLine = true, maxLength = FieldLimit.NAME, error = Validate.name(name))
                PhoneField(phone, { phone = it }, Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    runner.run {
                        val id = container.repo.saveCustomer(null, name, phone)
                        onSaved(CustomerEntity(id, name.trim(), phone.trim().ifBlank { null }))
                    }
                },
                enabled = !runner.busy && Validate.name(name) == null && Validate.phone(phone) == null,
            ) { Text(str(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
    )
}

/* ============================================================ Payments */

/** Method, amount, the chosen method's own details (nothing else), and a note. */
@Composable
fun PaymentFields(draft: PaymentDraft, onChange: (PaymentDraft) -> Unit, currency: String, maxMinor: Long, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DropdownField(str(R.string.payment_method), PaymentMethod.entries, draft.method, { str(it.labelRes) },
                { it?.let { m -> onChange(draft.copy(method = m)) } }, Modifier.weight(1f))
            NumberField(draft.amountText, { onChange(draft.copy(amountText = it)) }, str(R.string.amount), Modifier.weight(1f), prefix = currency,
                error = draft.problem(maxMinor)?.takeIf { it == R.string.pay_error_amount || it == R.string.pay_error_too_much }?.let { str(it) })
        }
        draft.method.fields.forEach { field ->
            val label = str(field.labelRes) + if (field in draft.method.required) " *" else ""
            val set = { v: String -> onChange(draft.copy(values = draft.values + (field.key to v))) }
            when (field) {
                PaymentField.CHEQUE_STATUS -> DropdownField(label, PaymentMethod.CHEQUE_STATUSES, draft.value(field).ifBlank { "pending" },
                    { chequeStatusLabel(it) }, { it?.let(set) }, Modifier.fillMaxWidth())
                PaymentField.PROVIDER -> Column {
                    FormField(draft.value(field), set, label, Modifier.fillMaxWidth(), singleLine = true, maxLength = 40)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentMethod.MOBILE_PROVIDERS.forEach { p ->
                            TextButton(onClick = { set(p) }) { Text(p) }
                        }
                    }
                }
                PaymentField.CARD_LAST4, PaymentField.ACCOUNT_LAST4 -> NumberField(draft.value(field), { if (it.length <= 4) set(it) }, label,
                    Modifier.fillMaxWidth(), decimal = false,
                    error = str(R.string.pay_error_last4).takeIf { draft.value(field).isNotEmpty() && draft.value(field).length != 4 })
                PaymentField.CHEQUE_DATE -> FormField(draft.value(field), set, label, Modifier.fillMaxWidth(), singleLine = true, maxLength = 10,
                    hint = str(R.string.pay_date_hint))
                else -> FormField(draft.value(field), set, label, Modifier.fillMaxWidth(), singleLine = true,
                    maxLength = if (field == PaymentField.DESCRIPTION) 255 else 100)
            }
        }
        FormField(draft.note, { onChange(draft.copy(note = it)) }, str(R.string.note_optional), Modifier.fillMaxWidth(), singleLine = true, maxLength = 1000)
        if (draft.method.fields.any { it.isLast4 }) Text(str(R.string.pay_sensitive_warning), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Records a new payment ([existing] null) or corrects one. [maxMinor]: what may be paid with it. */
@Composable
fun PaymentDialog(
    title: String, initial: PaymentDraft, maxMinor: Long, currency: String, busy: Boolean,
    onSave: (PaymentDraft) -> Unit, onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(str(R.string.due_x, Fmt.money(currency, Money.fromMinor(maxMinor))), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(8.dp))
                PaymentFields(draft, { draft = it }, currency, maxMinor, Modifier.padding(top = 8.dp))
                draft.problem(maxMinor)?.takeIf { it != R.string.pay_error_amount && it != R.string.pay_error_too_much }?.let {
                    Text(str(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }, enabled = !busy && draft.problem(maxMinor) == null) { Text(str(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
    )
}

/** Paid / Partly paid / Due (or Cancelled), coloured like the web panel. */
@Composable
fun PaymentStatusChip(sale: SaleEntity, modifier: Modifier = Modifier) {
    val (label, color) = when {
        sale.status == SaleStatus.CANCELLED -> str(R.string.cancelled) to MaterialTheme.colorScheme.error
        sale.paymentStatus == PaymentStatus.DUE -> str(R.string.pay_status_due) to MaterialTheme.colorScheme.error
        sale.paymentStatus == PaymentStatus.PARTIAL -> str(R.string.pay_status_partial) to Color(0xFFB45309)
        else -> str(R.string.pay_status_paid) to MaterialTheme.colorScheme.secondary
    }
    Surface(modifier, shape = RoundedCornerShape(50), color = color.copy(alpha = 0.12f)) {
        Text(label, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = color)
    }
}
