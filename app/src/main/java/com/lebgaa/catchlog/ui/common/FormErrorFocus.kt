package com.lebgaa.catchlog.ui.common

import android.graphics.Rect
import com.google.android.material.textfield.TextInputLayout
import com.lebgaa.catchlog.domain.result.FieldError

/**
 * Moves keyboard/accessibility focus to the first invalid field when a validation
 * failure first appears. Subsequent edits retain the user's current focus.
 */
class FormErrorFocus {
    private var activeFields: Set<String> = emptySet()

    fun focusFirstNewError(
        errors: Map<String, FieldError>,
        orderedFields: List<Pair<String, TextInputLayout>>,
    ) {
        val active = orderedFields.asSequence()
            .map { it.first }
            .filter { errors.containsKey(it) }
            .toSet()
        val justBecameInvalid = activeFields.isEmpty() && active.isNotEmpty()
        activeFields = active
        if (!justBecameInvalid) return

        val layout = orderedFields.firstOrNull { errors.containsKey(it.first) }?.second ?: return
        val target = layout.editText ?: layout
        target.post {
            if (!target.isAttachedToWindow) return@post
            target.requestFocus()
            target.requestRectangleOnScreen(Rect(0, 0, target.width, target.height), true)
        }
    }
}
