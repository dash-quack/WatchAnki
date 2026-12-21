package com.watchanki.wear.gesture

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics

/**
 * Layer 2 + Layer 3 gesture integration hook:
 * - On Wear OS 5/6 (API 33–36, Galaxy Watch 6 today): exposes clean Accessibility semantics &
 *   custom actions for Samsung Universal Gestures (Pinch / Double Pinch / Clench / Rotate).
 * - On Wear OS 7+ (API 37, Wear Compose M3 1.7.2+): centralizes the drop-in point for
 *   `Modifier.oneHandedGesture(...)` without breaking API 36 compilation.
 */
fun Modifier.watchOneHandedAction(
    label: String,
    enabled: Boolean,
    isPrimary: Boolean = true,
    onAction: () -> Unit,
    secondaryUndoLabel: String? = null,
    onSecondaryUndo: (() -> Unit)? = null,
): Modifier {
    if (!enabled) return this
    return this.semantics(mergeDescendants = false) {
        role = Role.Button
        contentDescription = label
        if (secondaryUndoLabel != null && onSecondaryUndo != null) {
            customActions = listOf(
                CustomAccessibilityAction(label) {
                    onAction()
                    true
                },
                CustomAccessibilityAction(secondaryUndoLabel) {
                    onSecondaryUndo()
                    true
                },
            )
        } else if (isPrimary) {
            customActions = listOf(
                CustomAccessibilityAction(label) {
                    onAction()
                    true
                },
            )
        }
    }
}
