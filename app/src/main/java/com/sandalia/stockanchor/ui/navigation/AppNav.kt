package com.sandalia.stockanchor.ui.navigation

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Column
import com.sandalia.stockanchor.ui.components.AnchoredBanner
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import com.sandalia.stockanchor.util.Analytics
import androidx.annotation.StringRes
import com.sandalia.stockanchor.R
import com.sandalia.stockanchor.util.str
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sandalia.stockanchor.domain.Perm
import com.sandalia.stockanchor.ui.components.LocalContainer
import com.sandalia.stockanchor.ui.components.EmptyState
import com.sandalia.stockanchor.ui.components.ListDetail
import com.sandalia.stockanchor.ui.components.LocalOpenPaywall
import com.sandalia.stockanchor.ui.components.LocalTwoPane
import com.sandalia.stockanchor.ui.screens.AccountScreen
import com.sandalia.stockanchor.ui.screens.BackupScreen
import com.sandalia.stockanchor.ui.screens.CategoriesScreen
import com.sandalia.stockanchor.ui.screens.DashboardScreen
import com.sandalia.stockanchor.ui.screens.DataToolsScreen
import com.sandalia.stockanchor.ui.screens.ExpensesScreen
import com.sandalia.stockanchor.ui.screens.InvoiceScreen
import com.sandalia.stockanchor.ui.screens.LowStockScreen
import com.sandalia.stockanchor.ui.screens.MoreScreen
import com.sandalia.stockanchor.ui.screens.MovementsScreen
import com.sandalia.stockanchor.ui.screens.PaywallScreen
import com.sandalia.stockanchor.ui.screens.ProductDetailScreen
import com.sandalia.stockanchor.ui.screens.ProductEditScreen
import com.sandalia.stockanchor.ui.screens.ProductsScreen
import com.sandalia.stockanchor.ui.screens.PurchaseScreen
import com.sandalia.stockanchor.ui.screens.PurchasesScreen
import com.sandalia.stockanchor.ui.screens.SalesScreen
import com.sandalia.stockanchor.ui.screens.SellScreen
import com.sandalia.stockanchor.ui.screens.SettingsScreen
import com.sandalia.stockanchor.ui.screens.SubscriptionScreen
import com.sandalia.stockanchor.ui.screens.SuppliersScreen
import com.sandalia.stockanchor.ui.screens.CustomersScreen
import com.sandalia.stockanchor.ui.screens.CustomerScreen
import com.sandalia.stockanchor.ui.screens.TeamScreen
import com.sandalia.stockanchor.ui.screens.TransfersScreen
import com.sandalia.stockanchor.ui.screens.WarehousesScreen

object Routes {
    const val DASHBOARD = "dashboard"
    const val PRODUCTS = "products"
    const val SELL = "sell"
    const val SALES = "sales"
    const val MORE = "more"
    const val PRODUCT_EDIT = "product_edit/{id}"
    const val PRODUCT = "product/{id}"
    const val CATEGORIES = "categories"
    const val WAREHOUSES = "warehouses"
    const val SUPPLIERS = "suppliers"
    const val CUSTOMERS = "customers"
    const val CUSTOMER = "customer/{id}"
    const val PURCHASE = "purchase"
    const val PURCHASES = "purchases"
    const val INVOICE = "invoice/{id}"
    const val TRANSFERS = "transfers"
    const val MOVEMENTS = "movements?productId={productId}"
    const val LOW_STOCK = "low_stock"
    const val DATA = "data"
    const val TEAM = "team"
    const val BACKUPS = "backups"
    const val PAYWALL = "paywall"
    const val ACCOUNT = "account?mode={mode}"
    const val SUBSCRIPTION = "subscription"
    const val SETTINGS = "settings"
    const val EXPENSES = "expenses"

    fun productEdit(id: Long = 0) = "product_edit/$id"
    fun product(id: Long) = "product/$id"
    fun invoice(id: Long) = "invoice/$id"
    fun customer(id: Long) = "customer/$id"
    fun movements(productId: Long? = null) = "movements?productId=${productId ?: -1}"
    /** mode: "upgrade" (after a purchase or promo code: create an account or sign in) or "login" (sign in only) */
    fun account(mode: String) = "account?mode=$mode"
}

private val MAX_CONTENT_WIDTH = 840.dp
private val MAX_TWO_PANE_WIDTH = 1400.dp
private val RAIL_MIN_WIDTH = 600.dp
private val TWO_PANE_MIN_WIDTH = 720.dp
/** Phones held sideways are wide but too low for two panes. */
private val TWO_PANE_MIN_HEIGHT = 480.dp

/**
 * A screen at a readable width: forms and lists aren't stretched on tablets and unfolded foldables. [wide] screens put
 * two panes side by side there and may use more of the window.
 */
private fun NavGraphBuilder.screen(
    route: String, arguments: List<NamedNavArgument> = emptyList(), wide: Boolean = false, content: @Composable (NavBackStackEntry) -> Unit,
) = composable(route, arguments) { entry ->
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = if (wide && LocalTwoPane.current) MAX_TWO_PANE_WIDTH else MAX_CONTENT_WIDTH)) { content(entry) }
    }
}

private data class Tab(val route: String, @StringRes val labelRes: Int, val icon: ImageVector, val selectedIcon: ImageVector) {
    val label: String get() = str(labelRes)
}

private val tabs = listOf(
    Tab(Routes.DASHBOARD, R.string.dashboard, Icons.Outlined.Dashboard, Icons.Filled.Dashboard),
    Tab(Routes.PRODUCTS, R.string.products, Icons.Outlined.Inventory2, Icons.Filled.Inventory2),
    Tab(Routes.SELL, R.string.sell, Icons.Outlined.PointOfSale, Icons.Filled.PointOfSale),
    Tab(Routes.SALES, R.string.sales, Icons.AutoMirrored.Outlined.ReceiptLong, Icons.AutoMirrored.Filled.ReceiptLong),
    Tab(Routes.MORE, R.string.more, Icons.Outlined.Apps, Icons.Filled.Apps),
)

/** Screens with a banner: low-risk browsing only. */
private val BANNER_ROUTES = setOf(Routes.DASHBOARD, Routes.PRODUCTS, Routes.CATEGORIES)

@Composable
fun AppNav(startRoute: String?, onStartRouteConsumed: () -> Unit) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val session by LocalContainer.current.session.state.collectAsStateWithLifecycle()
    // Members without sales.create don't get the Sell tab.
    val visibleTabs = tabs.filter { it.route != Routes.SELL || session.can(Perm.SALES_CREATE) }
    val showBar = tabs.any { it.route == current }
    // Analytics: which screen was opened, by its fixed route name only ("sale/{id}" → "sale"), never ids or arguments.
    val adsActivity = androidx.activity.compose.LocalActivity.current
    val ads = LocalContainer.current.ads
    LaunchedEffect(current) {
        // A natural break (after a saved sale or purchase) may end with a full-screen ad on a list screen.
        ads.interstitials.onScreen(current, adsActivity) { nav.currentDestination?.route }
        current?.substringBefore('/')?.substringBefore('?')?.takeIf { it.isNotBlank() }
            ?.let { Analytics.log(Analytics.Event.FEATURE_USED, "feature" to it) }
    }

    LaunchedEffect(startRoute) {
        if (startRoute != null) {
            // The NavHost below sets the graph on its first composition; navigating earlier crashes.
            snapshotFlow { nav.currentBackStackEntry }.first { it != null }
            // Dashboard means "leave whatever flow is open" (e.g. after the session ended), not a push on top of it.
            if (startRoute == Routes.DASHBOARD) nav.goHome() else nav.navigate(startRoute)
            onStartRouteConsumed()
        }
    }

    // Edge-to-edge: landscape cutouts and side navigation bars. The modifier consumes them for every screen below.
    BoxWithConstraints(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
    // Tabs at the side leave more height for the content on foldables, tablets and phones held sideways.
    val rail = maxWidth >= RAIL_MIN_WIDTH
    val twoPane = maxWidth >= TWO_PANE_MIN_WIDTH && maxHeight >= TWO_PANE_MIN_HEIGHT
    CompositionLocalProvider(LocalOpenPaywall provides { nav.navigate(Routes.PAYWALL) }, LocalTwoPane provides twoPane) {
        Row(Modifier.fillMaxSize()) {
        if (rail && showBar) NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
            Spacer(Modifier.weight(1f))
            visibleTabs.forEach { tab ->
                val selected = current == tab.route
                NavigationRailItem(
                    selected = selected,
                    onClick = { nav.switchTab(tab.route) },
                    icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = tab.label) },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                    colors = NavigationRailItemDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                )
            }
            Spacer(Modifier.weight(1f))
        }
        Scaffold(
            modifier = Modifier.weight(1f),
            bottomBar = {
                // The banner sits in its own strip above the tab bar on browsing screens only (never on forms,
                // payments, invoices, stock counts, import/export or account screens).
                Column {
                    if (current in BANNER_ROUTES) AnchoredBanner(if (showBar && !rail) Modifier else Modifier.navigationBarsPadding())
                if (showBar && !rail) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    visibleTabs.forEach { tab ->
                        val selected = current == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { nav.switchTab(tab.route) },
                            icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = tab.label) },
                            // Five tabs on a narrow screen: keep labels on one line ("Dashboard" used to wrap).
                            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        )
                    }
                }
                }
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { inner ->
            // Only the bottom bar is handled here; each screen's own top bar still needs the status bar inset.
            val bottom = PaddingValues(bottom = inner.calculateBottomPadding())
            NavHost(nav, startDestination = Routes.DASHBOARD, modifier = Modifier.fillMaxSize().padding(bottom).consumeWindowInsets(bottom)) {
                val back: () -> Unit = { nav.popBackStack() }

                screen(Routes.DASHBOARD, wide = true) { DashboardScreen(nav) }
                screen(Routes.PRODUCTS, wide = true) {
                    ListDetail({ id -> nav.navigate(Routes.product(id)) },
                        list = { selected, open -> ProductsScreen(nav, selected, open) },
                        detail = { id, close -> ProductDetailScreen(id, nav, close) },
                        placeholder = { EmptyState(Icons.Outlined.Inventory2, str(R.string.product), str(R.string.choose_product_to_see)) })
                }
                screen(Routes.SELL, wide = true) { SellScreen(onDone = { saleId -> nav.navigate(Routes.invoice(saleId)) }, nav = nav) }
                screen(Routes.SALES, wide = true) {
                    ListDetail({ id -> nav.navigate(Routes.invoice(id)) },
                        list = { selected, open -> SalesScreen(nav, selected, open) },
                        detail = { id, close -> InvoiceScreen(id, close) },
                        placeholder = { EmptyState(Icons.AutoMirrored.Outlined.ReceiptLong, str(R.string.invoice), str(R.string.choose_sale_to_see)) })
                }
                screen(Routes.MORE) { MoreScreen(nav) }

                screen(Routes.PRODUCT_EDIT, listOf(navArgument("id") { type = NavType.LongType })) {
                    ProductEditScreen(it.arguments?.getLong("id") ?: 0L, back)
                }
                screen(Routes.PRODUCT, listOf(navArgument("id") { type = NavType.LongType })) {
                    ProductDetailScreen(it.arguments?.getLong("id") ?: 0L, nav)
                }
                screen(Routes.CATEGORIES) { CategoriesScreen(back) }
                screen(Routes.WAREHOUSES) { WarehousesScreen(back) }
                screen(Routes.SUPPLIERS) { SuppliersScreen(back) }
                screen(Routes.CUSTOMERS) { CustomersScreen(back, onOpen = { id -> nav.navigate(Routes.customer(id)) }) }
                screen(Routes.CUSTOMER, listOf(navArgument("id") { type = NavType.LongType })) {
                    CustomerScreen(it.arguments?.getLong("id") ?: 0L, back, onInvoice = { id -> nav.navigate(Routes.invoice(id)) })
                }
                screen(Routes.PURCHASE, wide = true) { PurchaseScreen(back) }
                screen(Routes.PURCHASES) { PurchasesScreen(nav) }
                screen(Routes.INVOICE, listOf(navArgument("id") { type = NavType.LongType })) {
                    InvoiceScreen(it.arguments?.getLong("id") ?: 0L, back)
                }
                screen(Routes.TRANSFERS) { TransfersScreen(back) }
                screen(Routes.EXPENSES) { ExpensesScreen(back) }
                screen(Routes.MOVEMENTS, listOf(navArgument("productId") { type = NavType.LongType; defaultValue = -1L })) {
                    MovementsScreen(it.arguments?.getLong("productId")?.takeIf { id -> id > 0 }, back)
                }
                screen(Routes.LOW_STOCK) { LowStockScreen(nav) }
                screen(Routes.DATA) { DataToolsScreen(back) }
                screen(Routes.TEAM) { TeamScreen(back) }
                screen(Routes.BACKUPS) { BackupScreen(back) }
                screen(Routes.PAYWALL) { PaywallScreen(nav) }
                screen(Routes.ACCOUNT, listOf(navArgument("mode") { type = NavType.StringType; defaultValue = "login" })) {
                    AccountScreen(it.arguments?.getString("mode") ?: "login", nav)
                }
                screen(Routes.SUBSCRIPTION) { SubscriptionScreen(nav) }
                screen(Routes.SETTINGS) { SettingsScreen(nav) }
            }
        }
        }
    }
    }
}

fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Leaves a flow (sign in, sign out, activation) for the dashboard. Unlike [switchTab] it neither saves nor restores
 * tab state, which could bring the account screen straight back.
 */
fun NavHostController.goHome() {
    navigate(Routes.DASHBOARD) {
        popUpTo(graph.findStartDestination().id)
        launchSingleTop = true
    }
}
