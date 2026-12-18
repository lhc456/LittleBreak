package org.littlebreak.app

internal enum class BreakDelivery { NONE, IN_APP, NOTIFICATION, OVERLAY }

// Only an active, unlocked reminder can request an external surface.
internal fun breakDelivery(
    active: Boolean, inApp: Boolean, allowed: Boolean, interruptions: Boolean
): BreakDelivery = when {
    !active -> BreakDelivery.NONE
    inApp -> BreakDelivery.IN_APP
    allowed && interruptions -> BreakDelivery.OVERLAY
    else -> BreakDelivery.NOTIFICATION
}
