package com.sandalia.stockanchor.util

/**
 * Business currencies, the same list as the server (App\Support\Currencies): only 2-decimal currencies.
 * Changing the currency never converts amounts; it only changes how they are labelled.
 */
object Currencies {
    /** Code → symbol shown next to amounts. Symbols shared by several currencies are made unambiguous (US$, CA$). */
    val SYMBOLS: Map<String, String> = linkedMapOf(
        "BDT" to "৳", "INR" to "₹", "USD" to "US$", "SAR" to "ر.س", "EUR" to "€", "GBP" to "£", "PKR" to "₨",
        "AED" to "د.إ", "QAR" to "ر.ق", "EGP" to "E£", "MAD" to "د.م.", "NPR" to "रू", "LKR" to "Rs", "MYR" to "RM",
        "SGD" to "S$", "CAD" to "CA$", "AUD" to "A$", "CHF" to "CHF", "TRY" to "₺", "NGN" to "₦", "ZAR" to "R",
    )

    val CODES: List<String> get() = SYMBOLS.keys.toList()

    /** How the currency was chosen: from the app language (follows later language changes) or by the user. */
    const val SOURCE_AUTO = "auto"
    const val SOURCE_USER = "user"

    /** Unknown codes (a custom symbol typed in an older version) are shown as they are. */
    fun symbol(code: String): String = SYMBOLS[code.uppercase()] ?: code

    /** "BDT (৳)" for pickers. */
    fun label(code: String): String = symbol(code).let { if (it == code) code else "$code ($it)" }

    /** Bangla → BDT, Hindi → INR, English → USD, Arabic → SAR, any other language → EUR. */
    fun defaultForLanguage(languageTag: String?): String = when (languageTag.orEmpty().lowercase().substringBefore('-')) {
        "bn" -> "BDT"
        "hi" -> "INR"
        "en" -> "USD"
        "ar" -> "SAR"
        else -> "EUR"
    }

    /** Symbols older app versions stored instead of a code. */
    fun codeForLegacySymbol(symbol: String): String? = when (symbol.trim().uppercase()) {
        "৳", "BDT" -> "BDT"; "$", "US$", "USD" -> "USD"; "€", "EUR" -> "EUR"; "£", "GBP" -> "GBP"; "₹", "INR" -> "INR"
        "RS", "₨", "PKR" -> "PKR"
        else -> null
    }

    /**
     * The currency after the app language changes: an automatic default follows the language, a currency the user
     * chose is kept. Returns (code, source).
     */
    fun afterLanguageChange(code: String, source: String, newLanguageTag: String): Pair<String, String> =
        if (source == SOURCE_AUTO) defaultForLanguage(newLanguageTag) to SOURCE_AUTO else code to source
}
