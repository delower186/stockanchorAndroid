package com.sandalia.stockanchor.util

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.sandalia.stockanchor.BuildConfig

/**
 * Firebase Analytics, privacy first. Nothing is sent unless:
 *  - the app was built with a google-services.json (otherwise Firebase isn't set up and every call does nothing),
 *  - this is a release build, or a debug build made with -PanalyticsInDebug=true (for DebugView checks), and
 *  - the user's consent allows it ([setConsent], from the consent form shown by AdsManager).
 *
 * Events carry no personal or financial data: never names, phone numbers, emails, customer or supplier details,
 * product names, invoice contents, amounts tied to a person, transaction IDs, cheque, card or account numbers, or
 * free text. Event names and parameters are listed in [Event]; keep that list as the documentation.
 */
@SuppressLint("StaticFieldLeak")   // only ever the Application context
object Analytics {
    /** Every event the app logs, with its only allowed parameters. */
    object Event {
        /** A sale was saved. Params: payment_status (paid|partial|due), payment_method (cash|card|…|none), with_customer (0|1). */
        const val SALE_CREATED = "sale_created"
        /** A later payment was recorded on a sale. Params: payment_method. */
        const val PAYMENT_RECORDED = "payment_recorded"
        /** Purchase flow started / finished / failed. Params: product (premium|remove_ads), reason (failures: a short code). */
        const val PURCHASE_START = "purchase_flow_start"
        const val PURCHASE_COMPLETE = "purchase_complete"
        const val PURCHASE_FAILED = "purchase_failed"
        /** Remove Ads entitlement after a check. Params: entitled (0|1). */
        const val REMOVE_ADS_STATE = "remove_ads_state"
        /** A screen was opened. Params: feature (the route name without arguments, e.g. "sales", "sale"). */
        const val FEATURE_USED = "feature_used"
    }

    private var analytics: FirebaseAnalytics? = null

    fun init(context: Context) {
        if (!BuildConfig.ANALYTICS_ENABLED || FirebaseApp.getApps(context).isEmpty()) return
        analytics = FirebaseAnalytics.getInstance(context)
    }

    /**
     * Applies the consent result. [allowed]: consent was given, or isn't needed where the user lives.
     * Consent Mode v2: analytics storage only; ads-related storage and personalisation are never granted here.
     */
    fun setConsent(allowed: Boolean) {
        val a = analytics ?: return
        val granted = if (allowed) FirebaseAnalytics.ConsentStatus.GRANTED else FirebaseAnalytics.ConsentStatus.DENIED
        a.setConsent(mapOf(
            FirebaseAnalytics.ConsentType.ANALYTICS_STORAGE to granted,
            FirebaseAnalytics.ConsentType.AD_STORAGE to FirebaseAnalytics.ConsentStatus.DENIED,
            FirebaseAnalytics.ConsentType.AD_USER_DATA to FirebaseAnalytics.ConsentStatus.DENIED,
            FirebaseAnalytics.ConsentType.AD_PERSONALIZATION to FirebaseAnalytics.ConsentStatus.DENIED,
        ))
        a.setAnalyticsCollectionEnabled(allowed)
    }

    /** [params]: only short codes and counts (see [Event]); values are cut to 40 characters. */
    fun log(event: String, vararg params: Pair<String, Any>) {
        val a = analytics ?: return
        a.logEvent(event, Bundle().apply {
            params.forEach { (k, v) ->
                when (v) {
                    is Int -> putLong(k, v.toLong())
                    is Long -> putLong(k, v)
                    is Boolean -> putLong(k, if (v) 1 else 0)
                    else -> putString(k, v.toString().take(40))
                }
            }
        })
    }
}
