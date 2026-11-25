# Ads, Remove Ads and Firebase Analytics: setup

The code is complete. It needs a few values only you can supply. Until you add them, the app still builds and runs:
debug builds show Google's **test** ads, release builds show **no ads**, and no analytics are sent.

## 1. AdMob (banner ads, Basic plan only)

1. Create the app in the [AdMob console](https://apps.admob.com) and add one **Banner** ad unit.
2. Put both IDs in `~/.gradle/gradle.properties` (never commit them):
   ```properties
   ADMOB_APP_ID=ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY
   ADMOB_BANNER_ID=ca-app-pub-XXXXXXXXXXXXXXXX/ZZZZZZZZZZ
   ```
   Release builds use them. Debug builds always use Google's test IDs, so never tap live ads while testing.
   A banner ID without the app ID fails the build on purpose.
3. In AdMob, go to **Privacy & messaging** and publish a **GDPR** message (and a **US states** message if you serve the US).
   The app shows it through Google's UMP SDK on launch, requests ads only after consent, and offers
   **Settings → Ads & privacy → Privacy & ad settings** wherever Google requires it.
4. Add `app-ads.txt` to your developer website, as AdMob shows you.

Where ads appear: the bottom of the Dashboard, Products and Sales lists, labelled "Advertisement".
They never appear for Premium, after Remove Ads, without consent, or while selling, invoicing or paying.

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
