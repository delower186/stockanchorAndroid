package com.sandalia.stockanchor.ads

/**
 * Every limit on full-screen (interstitial) ads, in one place. These are product defaults, stricter than Google
 * requires; raising the frequency needs the product owner's approval.
 */
object AdFrequency {
    /** Completed core actions (see [com.sandalia.stockanchor.domain.UserAction]) before the very first interstitial. */
    const val MIN_ACTIONS_BEFORE_FIRST = 5
    /** Shortest gap between two interstitial impressions. */
    const val MIN_INTERVAL_MS = 3 * 60_000L
    /** Most interstitial impressions in one session. */
    const val MAX_PER_SESSION = 3
    /** A new session starts when the app comes back after at least this long in the background (or after a reboot). */
    const val SESSION_GAP_MS = 30 * 60_000L
}

/**
 * A moment in time, read once and passed in so the rules are testable. [uptime] is the monotonic clock
 * (SystemClock.elapsedRealtime: unaffected by changing the date and time) and only comparable within one [boot];
 * [wall] is only used across a reboot, when the uptime starts again from zero.
 */
data class AdClock(val uptime: Long, val wall: Long, val boot: Int)

/** What the rules remember; persisted (see InterstitialStateStore) so restarting the app can't reset a limit. */
data class InterstitialState(
    val lifetimeActions: Int = 0,
    val lastImpression: AdClock? = null,
    val sessionImpressions: Int = 0,
    /** Last time the app was seen in the foreground (start or stop), to tell a new session from a short break. */
    val lastSeen: AdClock? = null,
)

enum class Eligibility {
    OK,
    /** Premium, Remove Ads, no consent, or no interstitial ad unit configured. */
    ADS_OFF,
    NOT_ONBOARDED,
    TOO_FEW_ACTIONS,
    COOLDOWN,
    SESSION_LIMIT,
}

/**
 * The interstitial rules. Pure functions: no Android, no clock, no storage, so every rule has a unit test.
 * Where an ad may appear (after a saved sale or purchase, on a list screen) is decided by InterstitialAds.
 */
object InterstitialPolicy {

    /** Milliseconds since [then]: monotonic within one boot; across a reboot, wall time (never negative). */
    fun elapsed(then: AdClock, now: AdClock): Long =
        if (then.boot == now.boot && now.uptime >= then.uptime) now.uptime - then.uptime
        else (now.wall - then.wall).coerceAtLeast(0)

    fun eligibility(state: InterstitialState, now: AdClock, adsAllowed: Boolean, onboarded: Boolean): Eligibility = when {
        !adsAllowed -> Eligibility.ADS_OFF
        !onboarded -> Eligibility.NOT_ONBOARDED
        state.lifetimeActions < AdFrequency.MIN_ACTIONS_BEFORE_FIRST -> Eligibility.TOO_FEW_ACTIONS
        state.sessionImpressions >= AdFrequency.MAX_PER_SESSION -> Eligibility.SESSION_LIMIT
        state.lastImpression != null && elapsed(state.lastImpression, now) < AdFrequency.MIN_INTERVAL_MS -> Eligibility.COOLDOWN
        else -> Eligibility.OK
    }

    /** A core action was saved successfully. Failed or cancelled actions never reach here. */
    fun onAction(state: InterstitialState): InterstitialState = state.copy(lifetimeActions = state.lifetimeActions + 1)

    /** The SDK confirmed an impression (not merely a load or a show attempt). */
    fun onImpression(state: InterstitialState, now: AdClock): InterstitialState =
        state.copy(lastImpression = now, sessionImpressions = state.sessionImpressions + 1)

    /**
     * The app came to the foreground. A new session (impression count back to zero) only after
     * [AdFrequency.SESSION_GAP_MS] away or a reboot; rotation, screen changes and short breaks continue the session.
     * The 3-minute gap between ads always applies, sessions or not.
     */
    fun onForeground(state: InterstitialState, now: AdClock): InterstitialState {
        val last = state.lastSeen
        val newSession = last == null || last.boot != now.boot || elapsed(last, now) >= AdFrequency.SESSION_GAP_MS
        return state.copy(sessionImpressions = if (newSession) 0 else state.sessionImpressions, lastSeen = now)
    }

    fun onBackground(state: InterstitialState, now: AdClock): InterstitialState = state.copy(lastSeen = now)
}
