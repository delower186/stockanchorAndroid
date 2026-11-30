package com.sandalia.stockanchor.ui.components

import com.sandalia.stockanchor.R
import com.sandalia.stockanchor.util.str
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.sandalia.stockanchor.BuildConfig

/**
 * One anchored adaptive banner in a fixed strip above the bottom navigation (see AppNav for the screens), apart from
 * the screen's content so it can't be taken for a product or a record, and never over lists, buttons or system bars.
 * The strip's height is reserved from the ad size before the ad loads, so nothing jumps; it closes if no ad comes
 * (no fill, offline). Nothing is shown, and nothing requested, for Premium, after Remove Ads or without consent.
 * The request carries no app data.
 */
@Composable
fun AnchoredBanner(modifier: Modifier = Modifier) {
    val container = LocalContainer.current
    val show by container.ads.showAds.collectAsStateWithLifecycle()
    var failed by remember { mutableStateOf(false) }
    if (!show || failed) return
    val context = LocalContext.current
    BoxWithConstraints(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        val widthDp = maxWidth.value.toInt()
        val size = remember(widthDp) { AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp) }
        val adView = remember(widthDp) {
            AdView(context).apply {
                adUnitId = BuildConfig.ADMOB_BANNER_ID
                setAdSize(size)
                adListener = object : AdListener() {
                    override fun onAdFailedToLoad(error: LoadAdError) { failed = true }
                }
                loadAd(AdRequest.Builder().build())
            }
        }
        DisposableEffect(adView) { onDispose { adView.destroy() } }
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(str(R.string.advertisement), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, top = 2.dp))
            Box(Modifier.fillMaxWidth().height(size.height.dp), contentAlignment = Alignment.Center) {
                AndroidView(factory = { adView })
            }
        }
    }
}
