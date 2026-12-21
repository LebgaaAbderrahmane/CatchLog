package com.lebgaa.catchlog.ui.common

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.EditText
import java.util.Calendar
import java.util.TimeZone

/**
 * UTC date and date-time pickers shared by every date field. Values are always
 * stored/formatted in UTC (YYYY-MM-DD or YYYY-MM-DD HH:mm), matching the domain
 * and sync contract regardless of the device time zone.
 */
fun EditText.showUtcDatePicker(
    currentText: String? = text?.toString(),
    onPicked: (String) -> Unit,
) {
    val utc = TimeZone.getTimeZone("UTC")
    val calendar = Calendar.getInstance(utc)
    FormParsers.parseUtcDateMillis(currentText.orEmpty())?.let { calendar.timeInMillis = it }
    DatePickerDialog(
        context,
        { _, year, month, day ->
            val picked = Calendar.getInstance(utc).apply {
                clear()
                set(year, month, day, 0, 0, 0)
            }
            onPicked(FormParsers.formatUtcDate(picked.timeInMillis))
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH),
    ).show()
}

fun EditText.showUtcDateTimePicker(
    currentText: String? = text?.toString(),
    onPicked: (String) -> Unit,
) {
    val utc = TimeZone.getTimeZone("UTC")
    val calendar = Calendar.getInstance(utc)
    FormParsers.parseUtcDateTimeMillis(currentText.orEmpty())?.let { calendar.timeInMillis = it }
    val year = calendar.get(Calendar.YEAR)
    val month = calendar.get(Calendar.MONTH)
    val day = calendar.get(Calendar.DAY_OF_MONTH)
    val hour = calendar.get(Calendar.HOUR_OF_DAY)
    val minute = calendar.get(Calendar.MINUTE)
    DatePickerDialog(
        context,
        { _, pickedYear, pickedMonth, pickedDay ->
            TimePickerDialog(
                context,
                { _, pickedHour, pickedMinute ->
                    val picked = Calendar.getInstance(utc).apply {
                        clear()
                        set(pickedYear, pickedMonth, pickedDay, pickedHour, pickedMinute, 0)
                    }
                    onPicked(FormParsers.formatUtcDateTime(picked.timeInMillis))
                },
                hour,
                minute,
                true,
            ).show()
        },
        year,
        month,
        day,
    ).show()
}
