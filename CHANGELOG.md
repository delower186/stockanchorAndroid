# Changelog

All notable changes to the Stock Anchor Android app. Google Play release notes, in every app language, are in
[`play-release-notes/`](play-release-notes/).

## [1.2.0] - 2026-12-16

Tag `v1.2.0`, versionCode 12.

### Added
- **Foldables and tablets:** tabs move to the side, and wide screens show two panes: products with their details, sales
  with their invoice, the cart with the payment, stock received with its items, and a two-column Dashboard.

### Fixed
- Changing the language to or from Arabic now flips the layout right away; it used to need an app restart.
- The Dashboard chart's bars sat over the wrong days in Arabic.
- Dates in Arabic were scrambled when the phone's own language isn't Arabic ("16 Dec 2026" showed as "Dec 2026 16"), and so were
  quantities with a unit, such as "5 pcs", and plus and minus signs ("4+" instead of "+4").
- On some phones, counts in Arabic, Bengali and Hindi used different digits from the amounts beside them.
- On wide, low screens the Sell screen's total bar and tabs left almost no room for the cart.
- Fields in pop-up forms (team member, customer, supplier and others) were narrower than the ones beside them on wide screens.
- On narrow screens a date could break so that only "AM" or "PM" was on the next line.
- Invoice PDFs in Arabic are laid out right to left; only the words were Arabic before.
- The team sign-in screen in Arabic and German translated the Stock Anchor name literally.
- Suggested expense categories, the expense count, team roles and the plan's billing and status were always in English.
  Standard categories are still stored in English, so they match the web panel.

## [1.1.1] - 2026-12-07

Tag `v1.1.1`, versionCode 11.

### Added
- **Premium setup reminder.** Someone who buys Premium (or starts the free month) but doesn't finish creating the
  account now gets a "Your Premium is waiting" banner with **Finish setup** on the Dashboard. They also get a notification
  12 hours after the purchase, and a last one at 60 hours. Google Play cancels and refunds a purchase that isn't
  acknowledged within 3 days, and that can only happen once the account exists. An unclaimed purchase is also found
  when the app opens. Each reminder shows at most once, and none after the account is created.

### Fixed
- Plan names ("Monthly", "Yearly", "Free trial 1 month") stayed in the old language after a language change until the
  app restarted.
- The language menu in Settings crashed when the saved language code wasn't in its list.

### Changed
- Android Gradle Plugin 9.5.3.

## [1.1.0] - 2026-12-07

Tag `v1.1.0`, versionCode 10.

### Added
- **Customers (Premium):** More → Customers, with search by name or phone, invoice count and amount due. Customers can be
  added, edited and deleted. A customer's page lists each invoice with its status, total, paid and due. A customer can
  also be picked or added on the Sell screen without losing the cart.
- **Payments on sales:** paid in full, partly paid or due. Methods are cash, cheque, card, bank transfer, mobile
  payment and other. For cards and accounts, only the last 4 digits are kept. Payments can be recorded later,
  corrected and removed. The invoice, its PDF and the shared text show total, paid, due and every payment. The Sales
  list has Paid / Partly paid / Due labels and a payment filter.
- **Basic plan:** an optional customer name on a sale. It's printed on that invoice only; Basic doesn't create customer
  records.
- **Suppliers:** the same product can be bought from any supplier. The product page lists every supplier it was bought
  from, and Purchases and Products can be filtered by supplier.
- **Currency:** chosen per shop, starting from the phone's currency, and kept once chosen. It can be changed in
  Settings and at sign-up.
- **Remove Ads:** a one-time purchase, checked by the server and re-checked on every launch, with a Restore option.
- **Ads on the Basic plan:**
  - A banner above the tab bar on Dashboard, Products and Categories.
  - Occasional full-screen ads only after a sale or purchase has been saved, at most 3 per session and 3 minutes apart.
  - Never for Premium, after Remove Ads, or without consent. Consent is asked first, and "Privacy & ad settings" is in
    Settings.
- **Firebase Analytics:** follows the user's consent; sends no personal data, amounts or payment references.

### Fixed
- Google Play subscriptions are now acknowledged reliably. The app checks Google's answer, and retries each time it
  opens on Premium. Before, a purchase that was never acknowledged was refunded by Google after 3 days.
- Signing up for Premium no longer changed the shop's currency (a shop on Taka became US$).
- Back closed the app after a language change.
- A crash when the app opened from a notification and was then recreated.
- Settings showed the old currency after a language change.
- Picking a supplier on a purchase hid products bought from other suppliers.
- Impossible cheque dates (such as 2026-13-45) were accepted.
- A payment taken at checkout was timed when the cart was opened, not when the sale was completed.
