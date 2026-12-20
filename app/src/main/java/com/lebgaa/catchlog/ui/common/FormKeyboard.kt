package com.lebgaa.catchlog.ui.common

import android.graphics.Rect
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import com.google.android.material.textfield.TextInputEditText

/** Consistent keyboard Next behavior that moves focus and scrolls the next field into view. */
fun TextInputEditText.onImeNext() {
    setOnEditorActionListener { view, actionId, event ->
        val isNext = actionId == EditorInfo.IME_ACTION_NEXT ||
            actionId == EditorInfo.IME_ACTION_UNSPECIFIED &&
            isEnterKey(event)
        if (!isNext) return@setOnEditorActionListener false
        val next = view.focusSearch(View.FOCUS_DOWN)
        if (next != null && next != view) {
            next.requestFocus()
            next.post {
                if (next.isAttachedToWindow) {
                    next.requestRectangleOnScreen(Rect(0, 0, next.width, next.height), true)
                }
            }
        }
        true
    }
}

/** Explicit keyboard Done action (single-line forms only; never used for destructive dialogs). */
fun TextInputEditText.onImeDone(action: () -> Unit) {
    setOnEditorActionListener { _, actionId, event ->
        val isDone = actionId == EditorInfo.IME_ACTION_DONE ||
            actionId == EditorInfo.IME_ACTION_GO ||
            actionId == EditorInfo.IME_ACTION_SEND ||
            actionId == EditorInfo.IME_ACTION_UNSPECIFIED && isEnterKey(event)
        if (!isDone) return@setOnEditorActionListener false
        action()
        true
    }
}

/** Search fields apply live; Search/Enter dismisses the keyboard and clears focus. */
fun TextInputEditText.onImeSearch() {
    setOnEditorActionListener { view, actionId, event ->
        val isSearch = actionId == EditorInfo.IME_ACTION_SEARCH ||
            actionId == EditorInfo.IME_ACTION_UNSPECIFIED && isEnterKey(event)
        if (!isSearch) return@setOnEditorActionListener false
        val imm = view.context.getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
        view.clearFocus()
        true
    }
}

private fun isEnterKey(event: KeyEvent?): Boolean =
    event != null &&
        event.keyCode == KeyEvent.KEYCODE_ENTER &&
        event.action == KeyEvent.ACTION_DOWN
