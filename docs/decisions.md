# ArrowFlow Architectural & Compliance Decisions

**Last Verified:** 2026-12-01 (UTC 2026-11-30)  
**Scope:** Resolution of all `VERIFY` items from the Master Build Spec, documented spec nuances, and Section 15 pre-chosen defaults.

---

## 1. Resolved `VERIFY` Items (Spec Audit Trail)

### VERIFY-1: Google Play `targetSdk`, 64-bit, 16 KB Page Size, and AAB Requirements (Spec §1, §13.8)
- **Sources Verified (2026-12-01):**
  - Android Developers — *Target API level requirements for Google Play apps*: `https://developer.android.com/google/play/requirements/target-sdk` and `https://support.google.com/googleplay/android-developer/answer/11926878`
  - Android Developers — *64-bit requirement*: `https://developer.android.com/google/play/requirements/64-bit`
  - Android Developers — *Support 16 KB page sizes*: `https://developer.android.com/guide/practices/page-sizes`
  - Android Developers — *Android App Bundle FAQ*: `https://developer.android.com/guide/app-bundle/faq` and `https://support.google.com/googleplay/android-developer/answer/9842756`
- **Verified Facts:**
  1. **Target API Deadline:** Starting **August 31, 2026**, all new apps and app updates on Google Play (phones/tablets) must target **Android 16 (API level 36)** or higher (extension requestable to **November 1, 2026**).
  2. **64-bit Support:** All apps containing native (`.so`) code must ship 64-bit ABIs (`arm64-v8a`, `x86_64`). Pure Kotlin/Java apps comply automatically.
  3. **16 KB Memory Page Sizes:** Apps targeting API 35+ must support **16 KB memory page sizes** on 64-bit devices; starting **February 1, 2027**, updates lacking 16 KB ELF/ZIP alignment for native libraries are blocked on Google Play.
  4. **Android App Bundle (`.aab`):** Mandatory for all new Play apps since August 2021 (base compressed download limit 500 MB; cumulative 4 GB; legacy OBB unsupported).
- **Decision:** Configure `compileSdk = 37` (required by `androidx.core:core-ktx:1.19.1` and Compose BOM `2026.11.01`), `targetSdk = 36` (Google Play Android 16 mandate), and `minSdk = 24` across `build-logic` and `:app`; enforce `enableEdgeToEdge()` and `WindowInsets.safeDrawing` padding on all screens (mandatory under API 35/36 edge-to-edge enforcement); publish `.aab` via Play App Signing; audit any transitive `.so` libraries for 64-bit and 16 KB page alignment before release.

### VERIFY-2: Market Tracker Figures Caveat (Spec §2)
- **Sources Verified (2026-12-01):**
  - AppMagic (`https://appmagic.rocks`), Sensor Tower methodology documentation, and SocialPeta (`https://www.socialpeta.com`).
- **Verified Facts:**
  - Third-party market trackers (AppMagic, Sensor Tower, SocialPeta) do **not** observe first-party Apple App Store or Google Play downloads/revenue; Google and Apple do not disclose per-app financials.
  - Figures are ML extrapolations from device panels, public store rank scrapes, review velocity, and ad-creative spend proxies. Error margins widen substantially for mid/long-tail titles, emerging Android markets (including India), In-App Advertising (IAA) / hybrid-casual eCPM revenue, and post-ATT attribution.
- **Decision:** Treat all §2 numbers (e.g., category download volumes, regional share percentages, genre peak dates) as **directional benchmarks only** ("false precision" caveat). Calibrate ArrowFlow's live unit economics, retention curves, and eCPM/IAP targets using ArrowFlow's own soft-launch telemetry.

### VERIFY-3: Google Play Regional Pricing, India INR Minimum Floor, Tax/GST, and UPI (Spec §8.3)
- **Sources Verified (2026-12-01):**
  - Google Play Console Help — *Set up your app's prices*: `https://support.google.com/googleplay/android-developer/answer/1169984`
  - Supported locations & price ranges: `https://support.google.com/googleplay/android-developer/table/3541286`
  - Tax rates & VAT/GST handling: `https://support.google.com/googleplay/android-developer/answer/138000`
- **Verified Facts:**
  1. Apps published as **Free** can never be switched to Paid; ArrowFlow launches Free with IAPs and uses PPP-adjusted regional price templates.
  2. India Play Store minimum price floor is **₹10.00 INR** (standard max **₹84,000.00 INR**).
  3. Consumer storefront prices in India are **tax-inclusive** (including 18% GST on digital goods); Google collects and remits consumer-side GST as Marketplace/ECO. *(Cross-border Play service fee GST / Reverse Charge Mechanism obligations depend on the developer's legal/GST registration and require tax-advisor review before launch.)*
  4. **UPI**, cards, net banking, and carrier billing in India are handled natively by **Google Play Billing Library (`BillingClient`)**; third-party UPI SDKs are prohibited for digital in-app purchases.
- **Decision:** Price all India IAP SKUs at `>= ₹10` (e.g., ₹29 / ₹49 / ₹89 / ₹149) using Play Console regional pricing templates and `BillingClient` exclusively.

### VERIFY-4: India Digital Personal Data Protection (DPDP) Act 2023 & DPDP Rules 2025 (Spec §10.2)
- **Sources Verified (2026-12-01):**
  - Press Information Bureau (`https://pib.gov.in`) & Ministry of Electronics and Information Technology (`https://www.meity.gov.in`) notifications for the **DPDP Act, 2023** and **DPDP Rules, 2025** (gazette-notified November 13, 2025; PIB release November 14, 2025; Removal of Difficulties Order October 2026).
- **Verified Facts:**
  1. **Phased Enforcement:** Phase I (Nov 2025, DPBI setup), Phase II (Nov 13, 2026, Consent Manager framework), Phase III (**May 13, 2027**, hard compliance deadline for itemized notices, security safeguards, 72-hour breach reporting, erasure, and children's protections).
  2. **Notice & Consent:** Consent must be free, specific, informed, unconditional, and unambiguous, accompanied by an itemized notice in English and regional languages (including Hindi), with easy withdrawal.
  3. **Critical `<18` Rule:** Unlike US COPPA (`<13`) and Play's `13+` general audience setting, India's DPDP Act defines a child as **under 18 years old** and restricts behavioral tracking/targeted ads for `<18` users without verifiable parental consent once Phase III takes effect on May 13, 2027.
- **Decision:** Collect minimal data (derive country from locale/selection, never GPS; never upload contacts); expose EN + HI consent notices and account deletion; keep neutral age gate + UMP consent + Remote Config regional non-personalized ad flags decoupled so India `<18` non-personalized-ad enforcement can be switched on cleanly prior to May 13, 2027.

### VERIFY-5: Google Play User Data Policy — In-App & Web Account Deletion (Spec §10.2)
- **Sources Verified (2026-12-01):**
  - Google Play Console Help — *Complete Google Play's Data safety section* / Account Deletion Policy: `https://support.google.com/googleplay/android-developer/answer/10787469`
- **Verified Facts:**
  - Apps allowing users to create accounts (including Firebase Auth / Google Sign-In upgrades and persistent server profiles) must provide **both**:
    1. An **in-app deletion flow** that permanently deletes the account and server user data (deactivating/freezing is non-compliant).
    2. A **publicly accessible web deletion URL** usable in a browser without installing the app, declared in Play Console's Data safety form (a generic homepage or `mailto:` link alone is rejected).
- **Decision:** Implement `DELETE /v1/profile` in `:server`, `Settings > Account > Delete Account` in `:feature:settings`, and publish a dedicated web deletion endpoint/page in Play Console Data safety before submission.

### VERIFY-6: Google Play Console Closed Testing for New Personal Developer Accounts (Spec §10.4)
- **Sources Verified (2026-12-01):**
  - Google Play Console Help — *App testing requirements for new personal developer accounts*: `https://support.google.com/googleplay/android-developer/answer/14151465`
- **Verified Facts:**
  - Personal Play developer accounts created on or after **November 13, 2023** must run a closed test with at least **12 testers** (reduced from 20) who are **continuously opted-in for at least 14 consecutive days** and actively engage with the app before applying for Production track access. (Organization D-U-N-S verified accounts are exempt.)
- **Decision:** Schedule a minimum 14-day closed testing window with `>= 12` opted-in testers in the release timeline (or register an organization Play Console account) before production launch.

---

## 2. Spec Nuances & Conflict Resolutions

1. **Undo Does NOT Refund Lost Lives (Spec §3.1 vs §13.1):**
   - `GameState.undo()` reverts only the **last successful arrow removal** and returns `false` when the successful-move stack is empty.
   - Blocked taps (`MoveResult.Blocked`) decrement lives (`-1`) and are **not** pushed onto the undo stack; Undo never restores lost lives, preserving the 3-life limit and Extra Life reward loop.
2. **Tutorial Levels 1–3 Hand-Authored vs Levels 4–5 Tutorial Band (Spec §3.4 vs §4.4 & WS-4):**
   - **Levels 1–3** are hand-authored in `TutorialLevels` / `:feature:onboarding` (teaching clear-ray removal, blocked bump + life loss, and bent-arrow / two-step unlock within `< 10 s` of first launch).
   - **Levels 4–5** remain in the `DifficultyBand.TUTORIAL` parameter envelope (`4x4..5x5`, `3..6` arrows) and are generated/baked into the offline `1..100` `BakedLevelCatalog`, providing a smooth bridge into `EASY` (levels `6..40`).
3. **Subscriptions (`Arrow Pass`) Deferred to v1.1 (Spec §8.3 / WS-8 vs §15.6):**
   - **v1.0 Launch Storefront** ships non-consumables (`Remove Ads`, `Theme Packs`), a one-time `Starter Pack` (~level 10), consumables (`Hint` / `Undo` packs), and a single soft currency (`coins`).
   - **v1.1** adds `Arrow Pass` subscription only after `Remove Ads` validates IAP demand. `:core:billing` (`Entitlements`, `BillingManager`, `/v1/billing/verify`) retains clean `adFree` and extensible entitlement fields so subscriptions plug in cleanly without schema rewrites.

---

## 3. Section 15 Pre-Chosen Defaults & Core Technical Choices

| Area | Decision | Rationale |
|---|---|---|
| **Branding** | `ArrowFlow` (placeholder; pre-launch trademark check required) | Zero copied competitor names, icons, art, sounds, or layouts |
| **Board Renderer** | **Compose Canvas first** (`ArrowBoard` in `:core:designsystem`), behind `BoardRenderer` interface | Implements `Design System (Short) Critter Gates and ArrowFlow.md` + 26 PNGs (`ArrowFlow/`) geometry (`0.44f` normal / `0.50f` dense stroke, `0.20c` bend radius / `0.5c` centerline, round tail cap & join, single rounded triangle head `0.70c` x `0.55c`, `>= 0.20c` gap, ~20–24% darker outline, soft drop shadow on normal density, colorblind `ArrowLinePattern` + `ArrowTailMark`) directly from `:core:engine` cell paths; `SurfaceView`/`TextureView` fallback swappable if low-end profiling drops below 60 fps @ 250 arrows |
| **Visual Theme (Design System Short)** | **Classic Paper light default** (`#FBF7F2` bg, `#FFFDFB` board with 2 dp `#D9CBC2` border, `#2F2A2A`/`#5B4A4A` ink, `#2E7E76`/`#4FA59C` teal, `#F8AE50` amber, `#C93B38`/`#EF5350` danger) + 5 cosmetic themes (`MIDNIGHT` `#14182B`, `SUNSET`, `FOREST`, `OCEAN`, `MONO`) via `ArrowFlowTheme` tokens & 4-tab `GameTabBar` | Authoritative `Design System (Short) Critter Gates and ArrowFlow.md` + 26 PNGs (`ArrowFlow/`) superseding v2 dark-only; keeps board uncluttered with `>= 4.5:1` WCAG AA text & CTA contrast |
| **Typography & Icon Licenses** | **Fredoka** (display/numbers, SIL OFL 1.1) + **Inter** (body/settings, SIL OFL 1.1) + Material Icons Rounded (Apache 2.0) | Bundled in `core/designsystem/src/main/res/font/` with license texts recorded under `docs/licenses/Fredoka-OFL.txt` and `docs/licenses/Inter-OFL.txt`; `>= 14.sp` min size, `tnum` tabular figures, 200% font scaling |
| **Arrow Geometry & Colorblind Rules** | 6 Classic Paper arrow colors (`#3C6E9F`, `#62B0A8`, `#FF7E67`, `#F8AE50`, `#9A62B0`, `#6F7694`; brightened 12% on Midnight) with ~24% darker outlines, graph-colored per board; colorblind mode swaps to high-luminance-spread palette (`#1F4E8C`, `#7C3AED`, `#E8641B`, `#34A89A`, `#F472B6`, `#FCE36D`) + 6 `ArrowLinePattern` (`SOLID`, `DASHED`, `DOTTED`, `DASH_DOT`, `LONG_DASH`, `DOUBLE_DOT`) + 6 `ArrowTailMark` (`DOT`, `RING`, `SQUARE`, `DIAMOND`, `BAR`, `TRIANGLE`) | Ensures unambiguous single-head tube paths with `>= 0.20c` gaps; dense boards (`< 28 dp/cell`) drop shadow and raise stroke to `0.50f` with zoom/pan + minimap (`> 16x16`) |
| **Backend Stack** | Kotlin Ktor on Google Cloud Run + PostgreSQL (Cloud SQL) + Redis (Memorystore) | Shares pure-Kotlin `:core:engine` and `:core:levelgen` directly for authoritative replay validation |
| **Audience & Consent** | `13+` general audience, non-child-directed, neutral age screen + Google UMP SDK + AdMob non-child flags | Avoids child-directed AdMob restrictions while keeping India `<18` DPDP flags toggleable |
| **Ad Network** | AdMob first behind `AdsManager` | Cleanest Play/UMP integration; mediation adapters can be added behind `AdsManager` later |
| **Launch Languages** | English (`values/`) and Hindi (`values-hi/`), RTL-safe & pluralized | Covers primary global + India volume markets with zero hardcoded UI strings |
| **Subscriptions** | Deferred to `v1.1` | Reduces v1 billing/server edge cases while keeping entitlement interfaces ready |
| **Soft Launch** | 3 smaller markets including **India** | Validates retention, server scale, and ad/IAP economics before global rollout |
| **Toolchain & Build** | Gradle `9.3.1`, AGP `9.1.1` (built-in Kotlin), Kotlin `2.4.21`, KSP `2.3.14`, Hilt `2.60.1`, Detekt `2.0.0-alpha.7`, Ktlint `14.2.0` (`1.5.0` + compose rules `0.6.10`), JDK `17` | Modern AGP 9 + KSP2 stack with strict boundary checks and zero legacy `kapt` |
