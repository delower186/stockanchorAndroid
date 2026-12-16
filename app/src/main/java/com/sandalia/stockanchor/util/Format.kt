package com.sandalia.stockanchor.util

import androidx.annotation.StringRes
import com.sandalia.stockanchor.R
import java.text.DecimalFormat
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale

object Fmt {
    private val money = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2; maximumFractionDigits = 2
    }
    private val compact = DecimalFormat("#,##0.##")

    fun money(symbol: String, amount: Double): String {
        val text = "$symbol${money.format(kotlin.math.abs(amount))}"
        return if (amount < 0) signed("-", text) else text
    }

    /** 1.2K / 3.4M for dashboard tiles. */
    fun moneyShort(symbol: String, amount: Double): String {
        val abs = kotlin.math.abs(amount)
        val text = when {
            abs >= 1_000_000 -> "$symbol${compact.format(abs / 1_000_000)}M"
            abs >= 100_000 -> "$symbol${compact.format(abs / 1_000)}K"
            else -> return money(symbol, amount)
        }
        return if (amount < 0) signed("-", text) else text
    }

    /** [text] with a plus or minus in front, which right-to-left text would otherwise move behind it ("4+"). */
    fun signed(sign: String, text: String): String = isolate(sign + text)

    fun qty(q: Double): String = compact.format(q)

    /** "5 pcs"; units are often typed in Latin letters, so this needs the same protection as dates. */
    fun qtyUnit(q: Double, unit: String): String = isolate("${qty(q)} $unit")

    fun date(millis: Long): String = display(SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(millis)))
    fun dateTime(millis: Long): String = display(dateTimePlain(millis))
    fun time(millis: Long): String = display(SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(millis)))

    /** On screen a date stays on one line: on a narrow screen it moves to the next line whole, not just its "AM". */
    private fun display(date: String): String = isolate(date.replace(' ', '\u00A0'))

    /** For files (CSV): no invisible direction marks or special spaces. */
    fun dateTimePlain(millis: Long): String = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(millis))

    /**
     * Dates follow the phone's locale, so Arabic text can hold an English one, and "16 Dec 2026" then shows as
     * "Dec 2026 16". Unicode isolate marks (FSI … PDI) keep it in its own order.
     */
    fun isolate(text: String, rtl: Boolean = I18n.isRtl): String = if (rtl) "\u2068$text\u2069" else text

    fun movementLabel(type: String): String = when (type) {
        "purchase" -> str(R.string.purchase)
        "sale" -> str(R.string.sale)
        "sale_cancel" -> str(R.string.sale_cancelled)
        "transfer_in" -> str(R.string.transfer_in)
        "transfer_out" -> str(R.string.transfer_out)
        "adjustment" -> str(R.string.adjustment)
        "import" -> str(R.string.csv_import)
        else -> type.replaceFirstChar { it.uppercase() }
    }
}

object Dates {
    /** ISO-8601 from the API (e.g. 2026-10-26T08:00:00+00:00) → epoch millis. */
    fun parse(iso: String?): Long =
        iso?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: System.currentTimeMillis()

    private val zone: ZoneId get() = ZoneId.systemDefault()

    /** Epoch millis → ISO-8601 with this phone's offset, as the API expects. */
    fun iso(millis: Long): String = java.time.Instant.ofEpochMilli(millis).atZone(zone).toOffsetDateTime().toString()

    fun startOfDay(d: LocalDate = LocalDate.now()) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    fun endOfDay(d: LocalDate = LocalDate.now()) = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1

    /** [from, to] millis for "day", "month" or "year" containing [anchor]. */
    fun range(period: Period, anchor: LocalDate = LocalDate.now()): Pair<Long, Long> = when (period) {
        Period.DAY -> startOfDay(anchor) to endOfDay(anchor)
        Period.MONTH -> startOfDay(anchor.withDayOfMonth(1)) to endOfDay(anchor.withDayOfMonth(anchor.lengthOfMonth()))
        Period.YEAR -> startOfDay(anchor.withDayOfYear(1)) to endOfDay(anchor.withDayOfYear(anchor.lengthOfYear()))
    }
}

enum class Period(@StringRes val labelRes: Int, val sqlFormat: String) {
    DAY(R.string.today, "%H"),
    MONTH(R.string.this_month, "%Y-%m-%d"),
    YEAR(R.string.this_year, "%Y-%m");

    val label: String get() = str(labelRes)
}
