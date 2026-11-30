# Ads, Remove Ads and Firebase Analytics: setup

The code is complete. It needs a few values only you can supply. Until you add them, the app still builds and runs:
debug builds show Google's **test** ads, release builds show **no ads**, and no analytics are sent.

## 1. AdMob (Basic plan only: adaptive banners and capped interstitials)

1. Create the app in the [AdMob console](https://apps.admob.com) and add one **Banner** and one **Interstitial** ad unit.
2. Put the IDs in `~/.gradle/gradle.properties` (never commit them):
   ```properties
   ADMOB_APP_ID=ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY
   ADMOB_BANNER_ID=ca-app-pub-XXXXXXXXXXXXXXXX/ZZZZZZZZZZ
   ADMOB_INTERSTITIAL_ID=ca-app-pub-XXXXXXXXXXXXXXXX/WWWWWWWWWW
   ```
   - Release builds use them; leave one out and that ad type is off.
   - Debug builds always use Google's test IDs, so never tap live ads while testing.
   - The build stops on purpose if an ad unit is set without the app ID, or if these properties hold Google's test
     IDs. For a deliberate test build, add `-PallowTestAdsInRelease=true`.
3. In AdMob, go to **Privacy & messaging** and publish a **GDPR** message (and a **US states** message if you serve the US).
   The app shows it through Google's UMP SDK on launch, requests ads only after consent, and offers
   **Settings → Ads & privacy → Privacy & ad settings** wherever Google requires it.
4. Add `app-ads.txt` to your developer website, as AdMob shows you.

### Where ads appear

- **Banner:** one anchored adaptive banner in its own strip above the bottom tab bar, labelled "Advertisement", on
  **Dashboard, Products and Categories** only. Its height is reserved before it loads; it closes when no ad comes.
- **Interstitial:** only after a **sale or purchase was saved**, when the user next lands on Dashboard, Products,
  Sales or Purchases. It shows only if one is already loaded and nothing is open (dialog, menu, keyboard).
  Starting another task first (for example another sale) cancels it.
- **Never:** on launch or exit, during onboarding, on forms (sale, purchase, product, customer, supplier, stock count,
  payment), invoices, import/export or account screens, for Premium, after Remove Ads, or without consent.
- Ad requests carry no app data: no customers, suppliers, products, sales or payments.

### Interstitial limits (`app/src/main/java/com/sandalia/stockanchor/ads/InterstitialPolicy.kt`)

| Rule | Value |
|---|---|
| Onboarding | complete after the first saved sale |
| Completed actions before the first interstitial | 5 (saved sale, purchase, payment, new product, transfer) |
| Time between interstitials | 3 minutes (monotonic clock; survives restarts and reboots) |
| Interstitials per session | 3 |
| New session | after 30 minutes in the background, or a reboot |
| App-open / app-exit ads | none |

Only an impression the SDK confirms counts. Raising any of these needs the product owner's approval.

## 2. Remove Ads (one-time purchase)

1. **Play Console → Monetize → In-app products**: create the product ID `remove_ads` (non-consumable) and activate it.
   The ID must match `GOOGLE_PLAY_REMOVE_ADS_ID` on the server (default `remove_ads`) and `REMOVE_ADS_PRODUCT_ID` in
   `app/build.gradle.kts`.
2. The server verifies every purchase with Google Play (`POST /api/purchases/remove-ads`) using the same service account
   as subscriptions. Only the server's answer removes ads.
   - Refunded or revoked purchases stop counting the next time the app checks.
   - **Restore purchase** checks again.
3. Optional: enable RTDN (already set up for subscriptions); one-time product notifications are logged.
4. Test with Play's license testers on an internal testing track. A debug build with no Play product falls back to a fake
   test token, which only works when the server runs `SUBSCRIPTION_VERIFY_MODE=fake`.

## 3. Firebase Analytics

1. Create a Firebase project and add the Android app `com.sandalia.stockanchor`.
2. Download `google-services.json` to `app/google-services.json`.
   - Optional: use a separate test project at `app/src/debug/google-services.json`, so debug events never reach
     production data.
   - Without the file, Firebase isn't applied at all.
3. Debug builds send nothing unless built with `-PanalyticsInDebug=true`. To check events in DebugView:
   ```bash
   adb shell setprop debug.firebase.analytics.app com.sandalia.stockanchor
   ```
4. Collection is off by default (manifest) and is turned on only after the consent result allows it.
   - Consent Mode v2: analytics storage only.
   - Ad storage, ad user data and ad personalisation are always denied.
   - The advertising ID is not collected.

### Events (the full list; parameters are short codes only)

| Event | Parameters |
|---|---|
| `sale_created` | `payment_status` (paid / partial / due), `payment_method` (cash / cheque / card / bank_transfer / mobile / other / mixed / none), `with_customer` (0/1) |
| `payment_recorded` | `payment_method` |
| `purchase_flow_start`, `purchase_complete`, `purchase_failed` | `product` (premium / remove_ads), `reason` on failures |
| `remove_ads_state` | `entitled` (0/1) |
| `feature_used` | `feature`: the screen's route name, without ids |

Never sent: names, phone numbers, emails, customer, supplier or product details, amounts, invoice numbers, transaction
IDs, cheque, card, bank or mobile-wallet references, or free text.

## 4. Before release

- Update the **privacy policy** (admin panel → Pages) to cover:
  - AdMob ads and consent;
  - Firebase Analytics (usage events, no personal data);
  - Google Play purchases.
- **Play Console → App content**:
  - Ads: "Yes, contains ads".
  - Data safety: Device or other IDs (AdMob), App interactions (Analytics), and Purchase history; no data is sold.
