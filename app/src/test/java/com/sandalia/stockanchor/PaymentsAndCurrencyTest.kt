package com.sandalia.stockanchor

import com.sandalia.stockanchor.domain.PaymentDraft
import com.sandalia.stockanchor.domain.PaymentField
import com.sandalia.stockanchor.domain.PaymentMethod
import com.sandalia.stockanchor.domain.isRealDate
import com.sandalia.stockanchor.util.Currencies
import com.sandalia.stockanchor.util.Fmt
import com.sandalia.stockanchor.util.Money
import com.sandalia.stockanchor.util.PaymentStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentsAndCurrencyTest {

    // ---------------------------------------------------------------- money and payment status

    @Test
    fun moneyIsKeptInMinorUnitsWithoutFloatingPointDrift() {
        assertEquals(30L, Money.toMinor(0.1 + 0.2))              // 0.30000000000000004 → 30
        assertEquals(1999L, Money.toMinor(19.99))
        assertEquals(1250L, Money.parse("12.5"))
        assertEquals(1250L, Money.parse("12,50"))
        assertNull(Money.parse("12.345"))                         // more than 2 decimals
        assertNull(Money.parse("-1"))
        assertEquals("12.50", Money.plain(1250))
        assertEquals(12.5, Money.fromMinor(1250), 0.0)
    }

    @Test
    fun paidPartialAndDue() {
        assertEquals(PaymentStatus.PAID, PaymentStatus.of(20000, 20000))
        assertEquals(0L, PaymentStatus.due(20000, 20000))
        assertEquals(PaymentStatus.PARTIAL, PaymentStatus.of(20000, 7550))
        assertEquals(12450L, PaymentStatus.due(20000, 7550))
        assertEquals(PaymentStatus.DUE, PaymentStatus.of(20000, 0))
        assertEquals(20000L, PaymentStatus.due(20000, 0))
        assertEquals(PaymentStatus.PAID, PaymentStatus.of(0, 0))   // free sale
    }

    @Test
    fun aPaymentCantBeMoreThanWhatIsDue() {
        val cash = PaymentDraft(PaymentMethod.CASH, amountText = "150")
        assertNull(cash.problem(maxMinor = 15000))
        assertEquals(R.string.pay_error_too_much, cash.problem(maxMinor = 14999))
        assertEquals(R.string.pay_error_amount, cash.copy(amountText = "0").problem(15000))
        assertEquals(R.string.pay_error_amount, cash.copy(amountText = "").problem(15000))
    }

    // ---------------------------------------------------------------- methods ask only for their own details

    @Test
    fun eachMethodRequiresOnlyItsOwnDetails() {
        val base = PaymentDraft(amountText = "10")
        assertNull(base.copy(method = PaymentMethod.CASH).problem(1000))
        assertNull(base.copy(method = PaymentMethod.CARD).problem(1000))   // terminal details are optional

        val cheque = base.copy(method = PaymentMethod.CHEQUE)
        assertEquals(R.string.pay_error_required, cheque.problem(1000))
        val filledCheque = cheque.copy(values = mapOf("cheque_number" to "004512", "cheque_date" to "2026-11-30", "bank_name" to "City Bank"))
        assertNull(filledCheque.problem(1000))
        assertEquals("pending", filledCheque.details()["cheque_status"])
        assertEquals(R.string.pay_error_date, filledCheque.copy(values = filledCheque.values + ("cheque_date" to "30/11/2026")).problem(1000))

        assertEquals(R.string.pay_error_required, base.copy(method = PaymentMethod.BANK_TRANSFER).problem(1000))
        assertNull(base.copy(method = PaymentMethod.BANK_TRANSFER, values = mapOf("reference" to "NPSB-1")).problem(1000))

        val mobile = base.copy(method = PaymentMethod.MOBILE, values = mapOf("provider" to "bKash"))
        assertEquals(R.string.pay_error_required, mobile.problem(1000))      // transaction ID missing
        assertNull(mobile.copy(values = mobile.values + ("reference" to "TX9")).problem(1000))

        assertEquals(R.string.pay_error_required, base.copy(method = PaymentMethod.OTHER).problem(1000))
    }

    @Test
    fun onlyTheLastFourDigitsAreAcceptedAndOtherMethodsDetailsAreDropped() {
        val card = PaymentDraft(PaymentMethod.CARD, "10", values = mapOf("card_last4" to "4111111111111111"))
        assertEquals(R.string.pay_error_last4, card.problem(1000))
        val ok = card.copy(values = mapOf("card_last4" to "1111", "reference" to "AUTH7", "cheque_number" to "1", "provider" to "x"))
        assertNull(ok.problem(1000))
        assertEquals(mapOf("card_last4" to "1111"), ok.details())          // reference is sent separately, the rest dropped
        assertEquals("AUTH7", ok.reference())
        assertNull(PaymentDraft(PaymentMethod.CASH, "1", values = mapOf("reference" to "x")).reference())
        assertEquals(PaymentField.ACCOUNT_LAST4 in PaymentMethod.BANK_TRANSFER.fields, true)
    }

    // ---------------------------------------------------------------- currency

    @Test
    fun currencyDefaultsFollowTheLanguage() {
        assertEquals("BDT", Currencies.defaultForLanguage("bn-BD"))
        assertEquals("BDT", Currencies.defaultForLanguage("bn"))
        assertEquals("INR", Currencies.defaultForLanguage("hi"))
        assertEquals("USD", Currencies.defaultForLanguage("en"))
        assertEquals("SAR", Currencies.defaultForLanguage("ar"))
        assertEquals("EUR", Currencies.defaultForLanguage("es"))
        assertEquals("EUR", Currencies.defaultForLanguage("fr"))
        assertEquals("EUR", Currencies.defaultForLanguage("de"))
        assertEquals("EUR", Currencies.defaultForLanguage(null))
    }

    @Test
    fun aCurrencyTheUserChoseSurvivesALanguageChange() {
        // Automatic: follows the new language
        assertEquals("INR" to Currencies.SOURCE_AUTO, Currencies.afterLanguageChange("BDT", Currencies.SOURCE_AUTO, "hi"))
        // Chosen by the user: kept, whatever the language
        assertEquals("GBP" to Currencies.SOURCE_USER, Currencies.afterLanguageChange("GBP", Currencies.SOURCE_USER, "ar"))
        assertEquals("BDT" to Currencies.SOURCE_USER, Currencies.afterLanguageChange("BDT", Currencies.SOURCE_USER, "en"))
    }

    @Test
    fun amountsAreFormattedTheSameWayEverywhereWithUnambiguousSymbols() {
        assertEquals("US$", Currencies.symbol("USD"))
        assertEquals("CA$", Currencies.symbol("CAD"))
        assertEquals("৳", Currencies.symbol("BDT"))
        assertEquals("Tk", Currencies.symbol("Tk"))                         // custom symbol from an older version
        assertEquals("BDT (৳)", Currencies.label("BDT"))
        assertEquals("CHF", Currencies.label("CHF"))
        assertEquals("৳1,234.50", Fmt.money(Currencies.symbol("BDT"), 1234.5))
        assertEquals("-US$12.00", Fmt.money(Currencies.symbol("USD"), -12.0))
        assertEquals("USD", Currencies.codeForLegacySymbol("$"))
        assertEquals("BDT", Currencies.codeForLegacySymbol("৳"))
    }

    @Test
    fun chequeDateMustBeARealDate() {
        assertTrue(isRealDate("2026-11-30"))
        assertTrue(isRealDate("2028-02-29"))
        assertFalse(isRealDate("2026-13-45"))
        assertFalse(isRealDate("2026-02-30"))
        assertFalse(isRealDate("30/11/2026"))
    }
}
