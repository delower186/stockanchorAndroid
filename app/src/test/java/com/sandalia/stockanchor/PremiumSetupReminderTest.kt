package com.sandalia.stockanchor

import com.sandalia.stockanchor.work.PremiumSetupReminder
import org.junit.Assert.assertEquals
import org.junit.Test

/** Reminders for a purchase whose account wasn't created: Google cancels it 3 days after the purchase. */
class PremiumSetupReminderTest {
    private val hour = 60 * 60 * 1000L
    private val bought = 1_800_000_000_000L

    private fun at(hoursAfter: Long) = PremiumSetupReminder.planned(bought, bought + hoursAfter * hour)

    @Test
    fun justBought_remindsAfter12HoursAndOnTheLastDay() {
        assertEquals(listOf(12 * hour to false, 60 * hour to true), at(0))
    }

    @Test
    fun appOpenedLater_aMissedFirstReminderIsDueNow() {
        assertEquals(listOf(0L to false, 40 * hour to true), at(20))
    }

    @Test
    fun onTheLastDay_onlyTheLastReminder() {
        assertEquals(listOf(0L to true), at(61))
    }

    @Test
    fun afterGoogleCancelledIt_noReminders() {
        assertEquals(emptyList<Pair<Long, Boolean>>(), at(72))
    }
}
