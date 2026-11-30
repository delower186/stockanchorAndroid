package com.sandalia.stockanchor.ads

import android.content.Context
import androidx.core.content.edit

/** Keeps [InterstitialState] across app restarts, so restarting the app can't reset a limit. */
class InterstitialStateStore(context: Context) {
    private val prefs = context.getSharedPreferences("interstitial_ads", Context.MODE_PRIVATE)

    fun load(): InterstitialState = InterstitialState(
        lifetimeActions = prefs.getInt(K_ACTIONS, 0),
        lastImpression = clock(K_LAST),
        sessionImpressions = prefs.getInt(K_SESSION, 0),
        lastSeen = clock(K_SEEN),
    )

    fun save(s: InterstitialState) = prefs.edit {
        putInt(K_ACTIONS, s.lifetimeActions)
        putInt(K_SESSION, s.sessionImpressions)
        putClock(K_LAST, s.lastImpression)
        putClock(K_SEEN, s.lastSeen)
    }

    private fun clock(key: String): AdClock? =
        if (!prefs.contains("${key}_uptime")) null
        else AdClock(prefs.getLong("${key}_uptime", 0), prefs.getLong("${key}_wall", 0), prefs.getInt("${key}_boot", 0))

    private fun android.content.SharedPreferences.Editor.putClock(key: String, c: AdClock?) {
        if (c == null) {
            remove("${key}_uptime"); remove("${key}_wall"); remove("${key}_boot")
        } else {
            putLong("${key}_uptime", c.uptime); putLong("${key}_wall", c.wall); putInt("${key}_boot", c.boot)
        }
    }

    private companion object {
        const val K_ACTIONS = "lifetime_actions"
        const val K_SESSION = "session_impressions"
        const val K_LAST = "last_impression"
        const val K_SEEN = "last_seen"
    }
}
