package com.sandalia.stockanchor

import com.sandalia.stockanchor.domain.UserActions
import com.sandalia.stockanchor.domain.UserAction
import android.app.Application
import com.sandalia.stockanchor.ads.AdsManager
import com.sandalia.stockanchor.ads.RemoveAdsManager
import com.sandalia.stockanchor.billing.BillingManager
import com.sandalia.stockanchor.util.Analytics
import com.sandalia.stockanchor.data.local.AppDatabase
import com.sandalia.stockanchor.data.prefs.SessionStore
import com.sandalia.stockanchor.data.remote.ApiClient
import com.sandalia.stockanchor.data.repo.AccountManager
import com.sandalia.stockanchor.data.repo.StockRepository
import com.sandalia.stockanchor.data.repo.SyncManager
import com.sandalia.stockanchor.util.I18n
import com.sandalia.stockanchor.work.LowStockWorker
import com.sandalia.stockanchor.work.PremiumSetupReminder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

/** Manual dependency container — small enough that a DI framework would only add build time. */
class AppContainer(val app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val session = SessionStore(app)
    val db = AppDatabase.build(app)
    val api = ApiClient(session)
    val sync = SyncManager(db, api, session)
    /** Saved core actions: onboarding is complete after the first sale; the ad frequency rules count them. */
    val actions = UserActions()
    val repo = StockRepository(db, api, session, sync, actions)
    val account = AccountManager(api, session, sync)
    val billing = BillingManager(app, session, appScope)
    val removeAds = RemoveAdsManager(app, api, appScope)
    val ads = AdsManager(app, session, removeAds, actions, appScope)

    init {
        appScope.launch {
            actions.events.collect { if (it == UserAction.SALE && !session.current.onboarded) session.setOnboarded() }
        }
        // Paid but the account isn't created yet: remind before Google cancels the purchase (3 days); stop once it is.
        appScope.launch {
            session.state.map { it.pendingPurchaseSince.takeIf { _ -> it.unfinishedPremium } }.distinctUntilChanged()
                .collect { PremiumSetupReminder.sync(app, it) }
        }
    }

    /** Asks the server which Play subscription to sell. Offline, the last known one stays in use. */
    fun syncSubscriptionProduct() {
        appScope.launch {
            runCatching { api.call { subscriptionPlans() } }.getOrNull()?.productId?.let { billing.useProductId(it) }
        }
    }
}

class StockAnchorApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        I18n.init(this)
        Analytics.init(this)
        container = AppContainer(this)
        container.removeAds.connect()
        container.billing.connect()
        container.syncSubscriptionProduct()
        LowStockWorker.schedule(this)
    }
}
