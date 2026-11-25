package com.sandalia.stockanchor.ads

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.sandalia.stockanchor.BuildConfig
import com.sandalia.stockanchor.data.prefs.SessionStore
import com.sandalia.stockanchor.util.Analytics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Banner ads for the Basic plan. No ads for Premium subscribers or after Remove Ads was bought; then the ads SDK
 * isn't even started. Google's consent form (UMP: GDPR / TCF, US states) is asked first, and ads are only requested
 * once [ConsentInformation.canRequestAds] says so. The app works the same when ads can't load.
 */
class AdsManager(context: Context, session: SessionStore, removeAds: RemoveAdsManager, private val scope: CoroutineScope) {
    private val app = context.applicationContext
    private val consent: ConsentInformation = UserMessagingPlatform.getConsentInformation(app)
    private val sdkStarted = AtomicBoolean(false)

    private val canRequestAds = MutableStateFlow(consent.canRequestAds())
    private val _privacyOptionsRequired = MutableStateFlow(false)
    /** Show a "Privacy & ad settings" button (required by Google where the consent form applies). */
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired

    /** True when a banner may be shown right now. */
    val showAds: StateFlow<Boolean> = combine(session.state, removeAds.entitled, canRequestAds) { s, removed, allowed ->
        BuildConfig.ADMOB_BANNER_ID.isNotBlank() && !s.premiumActive && !removed && allowed
    }.stateIn(scope, SharingStarted.Eagerly, false)

    init {
        scope.launch { showAds.collect { if (it) startSdk() } }
    }

    /** Asks for (or refreshes) consent when the app opens. Also drives analytics consent. */
    fun gatherConsent(activity: Activity) {
        val params = ConsentRequestParameters.Builder().build()
        consent.requestConsentInfoUpdate(activity, params, {
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { _ -> afterConsent() }
        }, { _ -> afterConsent() })   // offline or misconfigured: keep whatever was decided before
        afterConsent()
    }

    /** The "Privacy & ad settings" form, where the user can change their choice at any time. */
    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { afterConsent() }
    }

    private fun afterConsent() {
        canRequestAds.value = consent.canRequestAds()
        _privacyOptionsRequired.value = consent.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        Analytics.setConsent(consent.canRequestAds())
    }

    private fun startSdk() {
        if (!sdkStarted.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) { MobileAds.initialize(app) {} }
    }
}
