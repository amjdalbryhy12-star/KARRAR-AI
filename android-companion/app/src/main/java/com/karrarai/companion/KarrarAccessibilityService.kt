package com.karrarai.companion

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Starter service only. It observes limited window/click event types.
 * It does not inspect screen text or perform gestures/actions in this version.
 */
class KarrarAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally no automated action. Add narrowly scoped, user-approved actions later.
    }

    override fun onInterrupt() {
        // No ongoing operation to interrupt in this starter version.
    }
}
