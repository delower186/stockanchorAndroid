package com.sandalia.stockanchor.ads

import android.app.Activity
import android.content.Context
import androidx.core.content.edit
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryPurchasesAsync
import com.sandalia.stockanchor.BuildConfig
import com.sandalia.stockanchor.R
import com.sandalia.stockanchor.data.remote.ApiClient
import com.sandalia.stockanchor.data.remote.ApiException
import com.sandalia.stockanchor.data.remote.RemoveAdsRequest
import com.sandalia.stockanchor.util.Analytics
import com.sandalia.stockanchor.util.str
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The one-time "Remove Ads" Play product ([BuildConfig.REMOVE_ADS_PRODUCT_ID]). Ads are removed only after our
 * server confirmed the purchase with Google Play (POST /purchases/remove-ads), never on the client's word alone.
 * Every launch checks again: Google Play's owned purchases (refunded / revoked ones drop out of that list) and,
 * when online, the server. Offline, the last confirmed answer is kept as long as Play still lists the purchase.
 * Runs its own BillingClient so the subscription code (BillingManager) stays untouched.
 */
class RemoveAdsManager(context: Context, private val api: ApiClient, private val scope: CoroutineScope) : PurchasesUpdatedListener {
    private val prefs = context.getSharedPreferences("remove_ads", Context.MODE_PRIVATE)
    private val client = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    private val _entitled = MutableStateFlow(prefs.getBoolean(K_ENTITLED, false))
    /** Ads are removed. */
    val entitled: StateFlow<Boolean> = _entitled

    private val _price = MutableStateFlow<String?>(null)
    /** Price from Google Play (null until loaded, or when the product isn't available). */
    val price: StateFlow<String?> = _price

    private val _pending = MutableStateFlow(false)
    /** Paid with a delayed method (e.g. cash at a store): ads are removed once Google confirms. */
    val pending: StateFlow<Boolean> = _pending

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    private var details: ProductDetails? = null

    /** Connects, loads the price and re-checks the purchase. Safe to call again (e.g. from "Restore"). */
    fun connect() {
        if (client.isReady) refresh() else client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) refresh()
            }
            override fun onBillingServiceDisconnected() = Unit
        })
    }

    fun buy(activity: Activity) {
        val d = details
        Analytics.log(Analytics.Event.PURCHASE_START, "product" to "remove_ads")
        if (d == null) {
            // Debug builds without Play Billing: a test token the server accepts in SUBSCRIPTION_VERIFY_MODE=fake.
            if (BuildConfig.ALLOW_TEST_PURCHASES) scope.launch { verify("test_remove_ads_${System.currentTimeMillis()}") }
            else _messages.tryEmit(str(R.string.remove_ads_unavailable))
            return
        }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build()))
            .build()
        client.launchBillingFlow(activity, params)
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases?.filter { BuildConfig.REMOVE_ADS_PRODUCT_ID in it.products }?.forEach { handle(it) }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> refresh()
            BillingClient.BillingResponseCode.USER_CANCELED -> Analytics.log(Analytics.Event.PURCHASE_FAILED, "product" to "remove_ads", "reason" to "cancelled")
            else -> {
                Analytics.log(Analytics.Event.PURCHASE_FAILED, "product" to "remove_ads", "reason" to "code_${result.responseCode}")
                _messages.tryEmit(str(R.string.purchase_failed_x, result.responseCode))
            }
        }
    }

    private fun handle(purchase: Purchase) {
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> scope.launch { verify(purchase.purchaseToken, purchase) }
            Purchase.PurchaseState.PENDING -> { _pending.value = true; _messages.tryEmit(str(R.string.remove_ads_pending)) }
            else -> Unit
        }
    }

    private fun refresh() {
        val query = QueryProductDetailsParams.newBuilder().setProductList(listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(BuildConfig.REMOVE_ADS_PRODUCT_ID)
                .setProductType(BillingClient.ProductType.INAPP).build()
        )).build()
        client.queryProductDetailsAsync(query) { _, result ->
            details = result.productDetailsList.firstOrNull()
            _price.value = details?.oneTimePurchaseOfferDetails?.formattedPrice
        }
        scope.launch {
            val owned = client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build())
            if (owned.billingResult.responseCode != BillingClient.BillingResponseCode.OK) return@launch   // Play unavailable: keep the last answer
            val purchase = owned.purchasesList.firstOrNull { BuildConfig.REMOVE_ADS_PRODUCT_ID in it.products }
            _pending.value = purchase?.purchaseState == Purchase.PurchaseState.PENDING
            when {
                purchase == null -> if (!prefs.getBoolean(K_TEST, false)) setEntitled(false)   // refunded, revoked or never bought
                purchase.purchaseState == Purchase.PurchaseState.PURCHASED -> verify(purchase.purchaseToken, purchase, quiet = true)
            }
        }
    }

    /** Asks the server; only its "entitled" answer removes ads. Network errors keep the previous state. */
    private suspend fun verify(token: String, purchase: Purchase? = null, quiet: Boolean = false) {
        try {
            val r = api.call { verifyRemoveAds(RemoveAdsRequest(token)) }
            setEntitled(r.entitled == true)
            prefs.edit { putBoolean(K_TEST, token.startsWith("test_") && r.entitled == true) }
            if (r.entitled == true) {
                if (purchase != null && !purchase.isAcknowledged) {
                    client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build())
                }
                if (!quiet) {
                    Analytics.log(Analytics.Event.PURCHASE_COMPLETE, "product" to "remove_ads")
                    _messages.tryEmit(str(R.string.remove_ads_thanks))
                }
            } else if (r.state == "pending") {
                _pending.value = true
            }
        } catch (e: ApiException) {
            // 422: Google Play didn't confirm it. Offline (0), busy (429) or server errors (5xx) keep the last answer.
            if (e.status == 422) setEntitled(false)
            if (!quiet) _messages.tryEmit(e.message ?: str(R.string.something_went_wrong))
        }
    }

    private fun setEntitled(value: Boolean) {
        if (_entitled.value != value || !prefs.contains(K_ENTITLED)) Analytics.log(Analytics.Event.REMOVE_ADS_STATE, "entitled" to value)
        _entitled.value = value
        prefs.edit { putBoolean(K_ENTITLED, value) }
    }

    private companion object {
        const val K_ENTITLED = "entitled"
        /** A debug-build test purchase (no Play purchase exists to re-check). */
        const val K_TEST = "test_purchase"
    }
}
