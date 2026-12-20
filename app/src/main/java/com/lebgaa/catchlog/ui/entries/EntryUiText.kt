package com.lebgaa.catchlog.ui.entries

import androidx.annotation.StringRes
import com.lebgaa.catchlog.R

fun parseEntryType(raw: String?): EntryType = when (raw) {
    EntryType.EXPENSE.name -> EntryType.EXPENSE
    EntryType.SALE.name -> EntryType.SALE
    else -> EntryType.CATCH
}

@StringRes
fun titleRes(type: EntryType): Int = when (type) {
    EntryType.CATCH -> R.string.entries_catches_title
    EntryType.EXPENSE -> R.string.entries_expenses_title
    EntryType.SALE -> R.string.entries_sales_title
}

@StringRes
fun addRes(type: EntryType): Int = when (type) {
    EntryType.CATCH -> R.string.entries_catches_add
    EntryType.EXPENSE -> R.string.entries_expenses_add
    EntryType.SALE -> R.string.entries_sales_add
}

@StringRes
fun newTitleRes(type: EntryType): Int = when (type) {
    EntryType.CATCH -> R.string.entry_catch_new_title
    EntryType.EXPENSE -> R.string.entry_expense_new_title
    EntryType.SALE -> R.string.entry_sale_new_title
}

@StringRes
fun editTitleRes(type: EntryType): Int = when (type) {
    EntryType.CATCH -> R.string.entry_catch_edit_title
    EntryType.EXPENSE -> R.string.entry_expense_edit_title
    EntryType.SALE -> R.string.entry_sale_edit_title
}
