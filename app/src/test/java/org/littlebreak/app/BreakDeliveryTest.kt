package org.littlebreak.app

import org.junit.Assert.assertEquals
import org.junit.Test

class BreakDeliveryTest {
    @Test fun inactiveOrLockedClearsAllSurfaces() {
        assertEquals(BreakDelivery.NONE, breakDelivery(false, false, true, true))
        assertEquals(BreakDelivery.NONE, breakDelivery(false, true, true, true))
    }

    @Test fun foregroundUsesOnlyTheInAppBanner() {
        assertEquals(BreakDelivery.IN_APP, breakDelivery(true, true, true, true))
        assertEquals(BreakDelivery.IN_APP, breakDelivery(true, true, false, true))
    }

    @Test fun backgroundWithoutPermissionOrDuringDoNotDisturbUsesNotifications() {
        assertEquals(BreakDelivery.NOTIFICATION, breakDelivery(true, false, false, true))
        assertEquals(BreakDelivery.NOTIFICATION, breakDelivery(true, false, true, false))
    }

    @Test fun switchingAppsDoesNotRestartTheReminder() {
        val cycle = ReminderCycle(60_000)
        cycle.update(0, 1, true)
        cycle.update(60_000, 1, true)
        for (inApp in listOf(false, true, false)) {
            cycle.update(61_000, 1, true)
            assertEquals(if (inApp) BreakDelivery.IN_APP else BreakDelivery.OVERLAY,
                breakDelivery(cycle.bannerUntil != null, inApp, true, true))
            assertEquals(66_000L, cycle.bannerUntil)
        }
        cycle.update(66_000, 1, true)
        assertEquals(126_000L, cycle.dueAt)
    }
}
