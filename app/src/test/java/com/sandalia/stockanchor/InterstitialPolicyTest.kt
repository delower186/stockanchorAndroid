package com.sandalia.stockanchor

import com.sandalia.stockanchor.ads.AdClock
import com.sandalia.stockanchor.ads.AdFrequency
import com.sandalia.stockanchor.ads.Eligibility
import com.sandalia.stockanchor.ads.InterstitialPolicy
import com.sandalia.stockanchor.ads.InterstitialState
import org.junit.Assert.assertEquals
import org.junit.Test

class InterstitialPolicyTest {
    private val minute = 60_000L
    private fun at(uptime: Long, wall: Long = 1_800_000_000_000L + uptime, boot: Int = 1) = AdClock(uptime, wall, boot)

    /** A user past onboarding with enough completed actions. */
    private fun ready(actions: Int = AdFrequency.MIN_ACTIONS_BEFORE_FIRST) =
        (1..actions).fold(InterstitialState()) { s, _ -> InterstitialPolicy.onAction(s) }

    private fun check(state: InterstitialState, now: AdClock, adsAllowed: Boolean = true, onboarded: Boolean = true) =
        InterstitialPolicy.eligibility(state, now, adsAllowed, onboarded)

    @Test
    fun notBeforeOnboarding() {
        assertEquals(Eligibility.NOT_ONBOARDED, check(ready(50), at(0), onboarded = false))
    }

    @Test
    fun notBeforeFiveCompletedActions() {
        assertEquals(Eligibility.TOO_FEW_ACTIONS, check(ready(4), at(0)))
        assertEquals(Eligibility.OK, check(ready(5), at(0)))
    }

    @Test
    fun onlyRecordedActionsCount() {
        // Failed or cancelled actions are never passed to onAction, so the count only moves on success.
        val s = InterstitialPolicy.onAction(InterstitialState())
        assertEquals(1, s.lifetimeActions)
    }

    @Test
    fun threeMinutesBetweenImpressions() {
        val shown = InterstitialPolicy.onImpression(ready(), at(10 * minute))
        assertEquals(Eligibility.COOLDOWN, check(shown, at(10 * minute + 3 * minute - 1)))
        assertEquals(Eligibility.OK, check(shown, at(13 * minute)))
    }

    @Test
    fun changingTheWallClockDoesNotSkipTheCooldown() {
        val shown = InterstitialPolicy.onImpression(ready(), at(10 * minute))
        // One minute of real (monotonic) time later, the date has been moved a day ahead.
        val now = AdClock(uptime = 11 * minute, wall = 1_800_000_000_000L + 10 * minute + 24 * 60 * minute, boot = 1)
        assertEquals(Eligibility.COOLDOWN, check(shown, now))
    }

    @Test
    fun cooldownSurvivesAReboot() {
        val shown = InterstitialPolicy.onImpression(ready(), at(50 * minute))
        // After a reboot the uptime restarts near zero: the wall clock decides.
        val oneMinuteLater = AdClock(uptime = 20_000, wall = 1_800_000_000_000L + 51 * minute, boot = 2)
        assertEquals(Eligibility.COOLDOWN, check(shown, oneMinuteLater))
        val fiveMinutesLater = AdClock(uptime = 20_000, wall = 1_800_000_000_000L + 55 * minute, boot = 2)
        assertEquals(Eligibility.OK, check(shown, fiveMinutesLater))
    }

    @Test
    fun atMostThreePerSession() {
        var s = ready()
        repeat(3) { i -> s = InterstitialPolicy.onImpression(s, at((i + 1) * 10 * minute)) }
        assertEquals(Eligibility.SESSION_LIMIT, check(s, at(60 * minute)))
    }

    @Test
    fun shortBreaksAndRestartsKeepTheSession() {
        var s = ready()
        s = InterstitialPolicy.onForeground(s, at(0))
        repeat(3) { i -> s = InterstitialPolicy.onImpression(s, at((i + 1) * 4 * minute)) }
        s = InterstitialPolicy.onBackground(s, at(13 * minute))
        // Back (or the process restarted) after 5 minutes: same session, still capped.
        s = InterstitialPolicy.onForeground(s, at(18 * minute))
        assertEquals(Eligibility.SESSION_LIMIT, check(s, at(19 * minute)))
    }

    @Test
    fun thirtyMinutesAwayStartsANewSession() {
        var s = ready()
        repeat(3) { i -> s = InterstitialPolicy.onImpression(s, at((i + 1) * 4 * minute)) }
        s = InterstitialPolicy.onBackground(s, at(13 * minute))
        s = InterstitialPolicy.onForeground(s, at(43 * minute))
        assertEquals(0, s.sessionImpressions)
        assertEquals(Eligibility.OK, check(s, at(44 * minute)))
    }

    @Test
    fun aRebootStartsANewSessionButKeepsTheCooldown() {
        var s = InterstitialPolicy.onImpression(ready(), at(10 * minute))
        s = InterstitialPolicy.onBackground(s, at(10 * minute + 5_000))
        val afterReboot = AdClock(uptime = 30_000, wall = 1_800_000_000_000L + 11 * minute, boot = 2)
        s = InterstitialPolicy.onForeground(s, afterReboot)
        assertEquals(0, s.sessionImpressions)
        assertEquals(Eligibility.COOLDOWN, check(s, afterReboot))
    }

    @Test
    fun noAdsWhenRemoveAdsPremiumOrNoConsent() {
        assertEquals(Eligibility.ADS_OFF, check(ready(), at(0), adsAllowed = false))
    }
}
