package com.lebgaa.catchlog.ui.entries

import androidx.annotation.StringRes
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.model.ExpenseCategory

@StringRes
fun expenseCategoryLabelRes(category: ExpenseCategory): Int = when (category) {
    ExpenseCategory.FUEL -> R.string.entry_category_fuel
    ExpenseCategory.BAIT -> R.string.entry_category_bait
    ExpenseCategory.ICE -> R.string.entry_category_ice
    ExpenseCategory.OTHER -> R.string.entry_category_other
}
