package com.sandalia.stockanchor.util

import com.sandalia.stockanchor.R

/**
 * Translated names for fixed values that are stored and synced in English (the server and web panel use the same
 * ones). Only the text shown is translated; a value that isn't listed is shown as it is.
 */
object Labels {
    private val EXPENSE_CATEGORY_NAMES = linkedMapOf(
        "Rent" to R.string.expense_rent,
        "Salaries" to R.string.expense_salaries,
        "Utilities" to R.string.expense_utilities,
        "Transport" to R.string.expense_transport,
        "Marketing" to R.string.expense_marketing,
        "Maintenance" to R.string.expense_maintenance,
        "Supplies" to R.string.expense_supplies,
        "Taxes & fees" to R.string.expense_taxes_fees,
        "Other" to R.string.expense_other,
    )

    /** Suggested categories (same list as the server / web panel); any text is accepted. */
    val EXPENSE_CATEGORIES: List<String> = EXPENSE_CATEGORY_NAMES.keys.toList()

    fun expenseCategory(key: String): String = EXPENSE_CATEGORY_NAMES[key]?.let { str(it) } ?: key

    /** The value to store for the text in the category field: the English name for a suggestion, else the text itself. */
    fun expenseCategoryKey(label: String): String = expenseCategoryKey(label) { str(EXPENSE_CATEGORY_NAMES.getValue(it)) }

    internal fun expenseCategoryKey(label: String, nameOf: (String) -> String): String =
        EXPENSE_CATEGORIES.firstOrNull { nameOf(it).equals(label.trim(), ignoreCase = true) } ?: label

    fun role(role: String): String = when (role) {
        "owner" -> str(R.string.role_owner)
        "admin" -> str(R.string.role_admin)
        "manager" -> str(R.string.role_manager)
        "staff" -> str(R.string.role_staff)
        else -> capitalized(role)
    }

    fun plan(plan: String): String = when (plan) {
        "monthly" -> str(R.string.monthly)
        "yearly" -> str(R.string.yearly)
        else -> capitalized(plan)
    }

    fun subscriptionStatus(status: String): String = when (status) {
        "active" -> str(R.string.subscription_active)
        "grace" -> str(R.string.subscription_grace)
        "canceled" -> str(R.string.subscription_canceled)
        "on_hold" -> str(R.string.subscription_on_hold)
        "paused" -> str(R.string.subscription_paused)
        "expired" -> str(R.string.subscription_expired)
        "pending" -> str(R.string.subscription_pending)
        else -> capitalized(status)
    }

    private fun capitalized(value: String) = value.replace('_', ' ').replaceFirstChar { it.uppercase() }
}
