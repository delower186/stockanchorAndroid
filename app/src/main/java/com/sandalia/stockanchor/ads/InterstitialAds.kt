package com.sandalia.stockanchor.ads

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.sandalia.stockanchor.BuildConfig
import com.sandalia.stockanchor.data.prefs.SessionStore
import com.sandalia.stockanchor.domain.UserAction
import com.sandalia.stockanchor.domain.UserActions
import com.sandalia.stockanchor.ui.navigation.Routes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/**
 * Full-screen ads at natural breaks only: after a sale or purchase was saved, when the user next lands on one of
 * [REST_ROUTES] (Dashboard, Products, Sales or Purchases list). Never on launch or exit, never on a form, payment,
 * invoice or result screen, never while a dialog or the keyboard is open, never for Premium or after Remove Ads.
 * The limits are in [AdFrequency] / [InterstitialPolicy]. An ad is optional: the saved work never waits for one; if
 * none is loaded at that moment nothing is shown and no replacement follows. Ad requests carry no app data.
 *
 * All state is touched on the main thread only.
 */
class InterstitialAds(
    private val app: Application,
    private val session: SessionStore,
    actions: UserActions,
    private val adsAllowed: StateFlow<Boolean>,
    private val startSdk: () -> Unit,
    private val scope: CoroutineScope,
) {
    private val store = InterstitialStateStore(app)
    private var state = store.load()
    private var ad: InterstitialAd? = null
    private var loading = false
    /** A sale or purchase was just saved: the next landing on a list screen may show an ad (once). */
    private var breakPending = false
    /** Screens that still belong to the finished task (a sale's invoice and the emptied Sell screen). */
    private var resultRoutes: Set<String> = emptySet()
    private var showing = false
    private var startedActivities = 0

    private val unitId get() = BuildConfig.ADMOB_INTERSTITIAL_ID

    init {
        scope.launch(Dispatchers.Main) { actions.events.collect { onAction(it) } }
        scope.launch(Dispatchers.Main) { actions.started.collect { if (breakPending) debug("pause ended: another task started"); breakPending = false } }
        // Premium, Remove Ads or withdrawn consent: an ad already loaded is thrown away, never shown.
        scope.launch(Dispatchers.Main) { adsAllowed.collect { allowed -> if (!allowed) { ad = null; breakPending = false } } }
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (startedActivities++ == 0) update(InterstitialPolicy.onForeground(state, now()))
            }
            override fun onActivityStopped(activity: Activity) {
                if (--startedActivities == 0) {
                    breakPending = false
                    update(InterstitialPolicy.onBackground(state, now()))
                }
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    private fun now() = AdClock(
        uptime = SystemClock.elapsedRealtime(),
        wall = System.currentTimeMillis(),
        boot = Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, 0),
    )

    private fun update(s: InterstitialState) {
        state = s
        store.save(s)
    }

    private fun eligibility() =
        InterstitialPolicy.eligibility(state, now(), adsAllowed.value && unitId.isNotBlank(), session.current.onboarded)

    private fun onAction(action: UserAction) {
        update(InterstitialPolicy.onAction(state))
        if (action.isBreak) {
            breakPending = true
            resultRoutes = if (action == UserAction.SALE) setOf(Routes.INVOICE, Routes.SELL) else emptySet()
            preload()
        }
    }

    /** Loads one ad while the user is still on the result screen, only when it could actually be shown. */
    private fun preload() {
        val eligibility = eligibility()
        if (ad != null || loading || eligibility != Eligibility.OK) return debug("no preload: ${if (ad != null) "already loaded" else if (loading) "loading" else eligibility}")
        startSdk()
        loading = true
        InterstitialAd.load(app, unitId, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(loaded: InterstitialAd) {
                loading = false
                if (adsAllowed.value) ad = loaded
                debug("loaded")
            }
            // No fill, offline, misconfigured: nothing to show this time; no immediate retry.
            override fun onAdFailedToLoad(error: LoadAdError) {
                loading = false
                debug("load failed: ${error.code}")
            }
        })
    }

    /**
     * A screen was opened. [currentRoute] reads the route again just before showing, in case the user moved on.
     * Any other screen ends the pause (the user started something else), except the screens of the finished task.
     */
    fun onScreen(route: String?, activity: Activity?, currentRoute: () -> String?) {
        if (route == null || !breakPending) return
        if (route !in REST_ROUTES) {
            if (route !in resultRoutes) { breakPending = false; debug("pause ended: opened $route") }
            return
        }
        breakPending = false   // one chance per pause: never later, at an unrelated moment
        val ref = WeakReference(activity ?: return)
        scope.launch(Dispatchers.Main) {
            delay(SETTLE_MS)
            val a = ref.get() ?: return@launch
            val loaded = ad ?: return@launch debug("skip on $route: nothing loaded")
            val eligibility = eligibility()
            if (showing || currentRoute() != route || !isCalm(a) || eligibility != Eligibility.OK) {
                return@launch debug("skip on $route: ${if (showing) "already showing" else if (currentRoute() != route) "moved on" else if (eligibility != Eligibility.OK) eligibility else "not calm"}")
            }
            ad = null
            showing = true
            loaded.fullScreenContentCallback = object : FullScreenContentCallback() {
                // Only a confirmed impression counts towards the limits.
                override fun onAdImpression() {
                    update(InterstitialPolicy.onImpression(state, now()))
                    debug("impression ${state.sessionImpressions} this session")
                }
                override fun onAdDismissedFullScreenContent() { showing = false }
                override fun onAdFailedToShowFullScreenContent(error: AdError) { showing = false }
            }
            loaded.show(a)
        }
    }

    /** In the foreground, nothing on top (dialog, sheet, menu, permission prompt) and no keyboard. */
    private fun isCalm(activity: Activity): Boolean {
        if (activity.isFinishing || activity.isDestroyed || !activity.hasWindowFocus()) return false
        if ((activity as? LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) != true) return false
        val insets = ViewCompat.getRootWindowInsets(activity.window.decorView) ?: return false
        return !insets.isVisible(WindowInsetsCompat.Type.ime())
    }

    /** Debug builds only: why an ad was or wasn't shown. Never app data. */
    private fun debug(message: String) {
        if (BuildConfig.DEBUG) android.util.Log.d("Interstitial", message)
    }

    companion object {
        /** List screens where a pause may end with an ad. Must match the NavHost routes. */
        val REST_ROUTES = setOf(Routes.DASHBOARD, Routes.PRODUCTS, Routes.SALES, Routes.PURCHASES)
        /** Let the screen settle (and any dialog appear) before checking again. */
        const val SETTLE_MS = 700L
    }
}
