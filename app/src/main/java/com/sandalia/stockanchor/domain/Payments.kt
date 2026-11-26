package com.sandalia.stockanchor.domain

import androidx.annotation.StringRes
import com.sandalia.stockanchor.R
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.sandalia.stockanchor.data.local.SalePaymentEntity
import com.sandalia.stockanchor.util.Money
import com.sandalia.stockanchor.util.str

/** A detail a payment method records. Keys match the server (App\Support\PaymentMethods::DETAIL_KEYS). */
enum class PaymentField(val key: String, @StringRes val labelRes: Int) {
    REFERENCE("reference", R.string.pay_reference),
    CHEQUE_NUMBER("cheque_number", R.string.pay_cheque_number),
    CHEQUE_DATE("cheque_date", R.string.pay_cheque_date),
    BANK_NAME("bank_name", R.string.pay_bank_name),
    CHEQUE_STATUS("cheque_status", R.string.pay_cheque_status),
    CARD_NETWORK("card_network", R.string.pay_card_network),
    CARD_LAST4("card_last4", R.string.pay_card_last4),
    ACCOUNT_LAST4("account_last4", R.string.pay_account_last4),
    PROVIDER("provider", R.string.pay_provider),
    DESCRIPTION("description", R.string.pay_description),
    ;

    /** Only the last 4 digits of a card or account are ever stored. */
    val isLast4 get() = this == CARD_LAST4 || this == ACCOUNT_LAST4
}

/**
 * How a sale was paid. To add a method, add it here and in App\Support\PaymentMethods on the server.
 * [fields] are shown in this order; [required] ones must be filled in. Never collect a full card number, CVV, PIN or OTP.
 */
enum class PaymentMethod(val key: String, @StringRes val labelRes: Int, val fields: List<PaymentField>, val required: Set<PaymentField>) {
    CASH("cash", R.string.pay_cash, emptyList(), emptySet()),
    CHEQUE(
        "cheque", R.string.pay_cheque,
        listOf(PaymentField.CHEQUE_NUMBER, PaymentField.CHEQUE_DATE, PaymentField.BANK_NAME, PaymentField.CHEQUE_STATUS),
        setOf(PaymentField.CHEQUE_NUMBER, PaymentField.CHEQUE_DATE, PaymentField.BANK_NAME),
    ),
    CARD("card", R.string.pay_card, listOf(PaymentField.REFERENCE, PaymentField.CARD_NETWORK, PaymentField.CARD_LAST4), emptySet()),
    BANK_TRANSFER(
        "bank_transfer", R.string.pay_bank_transfer,
        listOf(PaymentField.REFERENCE, PaymentField.BANK_NAME, PaymentField.ACCOUNT_LAST4), setOf(PaymentField.REFERENCE),
    ),
    MOBILE(
        "mobile", R.string.pay_mobile,
        listOf(PaymentField.PROVIDER, PaymentField.REFERENCE, PaymentField.ACCOUNT_LAST4), setOf(PaymentField.PROVIDER, PaymentField.REFERENCE),
    ),
    OTHER("other", R.string.pay_other, listOf(PaymentField.DESCRIPTION, PaymentField.REFERENCE), setOf(PaymentField.DESCRIPTION)),
    ;

    companion object {
        fun of(key: String?): PaymentMethod = entries.firstOrNull { it.key == key } ?: OTHER

        /** Suggested mobile financial services; any name is accepted. */
        val MOBILE_PROVIDERS = listOf("bKash", "Nagad", "Rocket", "Upay")

        val CHEQUE_STATUSES = listOf("pending", "cleared", "bounced")
    }
}

/** A payment being entered or edited. [values] holds the reference and the method's details by field key. */
data class PaymentDraft(
    val method: PaymentMethod = PaymentMethod.CASH,
    val amountText: String = "",
    val paidAt: Long = System.currentTimeMillis(),
    val values: Map<String, String> = emptyMap(),
    val note: String = "",
) {
    val amountMinor: Long? get() = Money.parse(amountText)?.takeIf { it > 0 }

    fun value(field: PaymentField) = values[field.key].orEmpty()

    /** Only the chosen method's fields, trimmed, empty ones dropped; cheques default to "pending". */
    fun details(): Map<String, String> {
        val keep = method.fields.filter { it != PaymentField.REFERENCE }.associate { it.key to value(it).trim() }.filterValues { it.isNotEmpty() }
        return if (method == PaymentMethod.CHEQUE) mapOf(PaymentField.CHEQUE_STATUS.key to "pending") + keep else keep
    }

    fun reference(): String? = value(PaymentField.REFERENCE).trim().takeIf { it.isNotEmpty() && PaymentField.REFERENCE in method.fields }

    /** The first problem as a string resource, or null when the payment can be saved. [maxMinor]: what is still due. */
    @StringRes
    fun problem(maxMinor: Long): Int? {
        val amount = amountMinor ?: return R.string.pay_error_amount
        if (amount > maxMinor) return R.string.pay_error_too_much
        method.required.firstOrNull { value(it).isBlank() }?.let { return R.string.pay_error_required }
        if (method.fields.any { it.isLast4 && value(it).isNotBlank() && !Regex("\\d{4}").matches(value(it).trim()) }) return R.string.pay_error_last4
        if (PaymentField.CHEQUE_DATE in method.fields && value(PaymentField.CHEQUE_DATE).isNotBlank() &&
            !isRealDate(value(PaymentField.CHEQUE_DATE).trim())
        ) return R.string.pay_error_date
        return null
    }
}

/** Description of the payment given to sales made before payment tracking (by the server and the database migration). */
const val LEGACY_PAYMENT_NOTE = "Recorded before payment tracking"

fun chequeStatusLabel(status: String): String = when (status) {
    "cleared" -> str(R.string.cheque_cleared)
    "bounced" -> str(R.string.cheque_bounced)
    else -> str(R.string.cheque_pending)
}

/** An existing payment as a draft to edit. */
fun SalePaymentEntity.toDraft(): PaymentDraft {
    val details: Map<String, String> = details?.let {
        runCatching { Gson().fromJson<Map<String, String>>(it, object : TypeToken<Map<String, String>>() {}.type) }.getOrNull()
    }.orEmpty()
    return PaymentDraft(
        method = PaymentMethod.of(method), amountText = Money.plain(amount), paidAt = paidAt,
        values = details + listOfNotNull(reference?.let { PaymentField.REFERENCE.key to it }), note = note.orEmpty(),
    )
}

/** One line for lists and invoices, e.g. "bKash · TX123 · ••1234" or "Cheque 004512 · City Bank · Pending". */
fun SalePaymentEntity.summary(): String {
    val d = toDraft()
    val m = d.method
    val last4 = listOf(PaymentField.CARD_LAST4, PaymentField.ACCOUNT_LAST4).map { d.value(it) }.firstOrNull { it.isNotBlank() }?.let { "••$it" }
    val parts = when (m) {
        PaymentMethod.CHEQUE -> listOf(str(m.labelRes) + " " + d.value(PaymentField.CHEQUE_NUMBER), d.value(PaymentField.BANK_NAME),
            chequeStatusLabel(d.value(PaymentField.CHEQUE_STATUS).ifBlank { "pending" }))
        PaymentMethod.MOBILE -> listOf(d.value(PaymentField.PROVIDER).ifBlank { str(m.labelRes) }, reference, last4)
        PaymentMethod.OTHER -> listOf(
            d.value(PaymentField.DESCRIPTION).let { if (it == LEGACY_PAYMENT_NOTE) str(R.string.pay_recorded_before_tracking) else it }.ifBlank { str(m.labelRes) },
            reference,
        )
        else -> listOf((str(m.labelRes) + " " + d.value(PaymentField.CARD_NETWORK)).trim(), d.value(PaymentField.BANK_NAME), reference, last4)
    }
    return parts.filterNot { it.isNullOrBlank() }.joinToString(" · ")
}

/** A real calendar date written YYYY-MM-DD ("2026-13-45" and "2026-02-30" are not). */
internal fun isRealDate(text: String): Boolean =
    Regex("\\d{4}-\\d{2}-\\d{2}").matches(text) &&
        runCatching { java.time.LocalDate.parse(text) }.isSuccess
