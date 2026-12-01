# ArrowFlow Step-by-Step Setup & Deployment Guide

This guide walks you through **every step** from installing the game on your Android phone right now to configuring **Signing, AdMob, Google Play Billing, Firebase, and the Cloud Run Backend** for production release.

---

## Step 1: Install & Test the App on Your Phone Right Now

### Why `app-release-unsigned.apk` gave "broken package"
- Android refuses to install an **unsigned** release APK (`app-release-unsigned.apk`). That error ("package appears to be corrupt" / "broken package") means it has no signing certificate yet.
- Use `app-debug.apk` for local testing on a phone, or sign the release APK using **Step 2**.

### Install `app-debug.apk` via USB (`adb`) or Phone File Manager
1. Enable **Developer Options -> USB Debugging** on your Android phone (or copy the APK onto the phone).
2. Build or locate the debug APK (using JDK 17):
   ```powershell
   $env:JAVA_HOME = "C:\Users\prate\.gradle\jdks\eclipse_adoptium-17-amd64-windows.2"
   $env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
   .\gradlew :app:assembleDebug --no-daemon --max-workers=4
   ```
3. Debug APK output path:
   - `app\build\outputs\apk\debug\app-debug.apk`
4. Install directly over USB:
   ```powershell
   C:\Users\prate\AppData\Local\Android\Sdk\platform-tools\adb.exe install -r app\build\outputs\apk\debug\app-debug.apk
   ```
   *(Or transfer `app-debug.apk` to your phone and tap it to install; uninstall any broken/older conflicting copy first.)*

---

## Step 2: Create a Release Keystore & Sign Release Builds

1. Generate a private upload keystore (**never commit `.jks` or passwords to git**):
   ```powershell
   keytool -genkey -v `
     -keystore "$HOME\arrowflow-release.jks" `
     -keyalg RSA -keysize 2048 -validity 10000 `
     -alias arrowflow
   ```
2. Create a gitignored `keystore.properties` in the repo root (or pass Gradle properties):
   ```properties
   storeFile=C:/Users/prate/arrowflow-release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=arrowflow
   keyPassword=YOUR_KEY_PASSWORD
   ```
   *(Add `keystore.properties` and `*.jks` to `.gitignore`.)*
3. Add `signingConfigs` inside `android { ... }` in `app/build.gradle.kts` and assign `signingConfig = signingConfigs.getByName("release")` under `buildTypes.release`.
4. Build the **signed** APK and Play Store `.aab`:
   ```powershell
   .\gradlew :app:assembleRelease :app:bundleRelease --no-daemon --max-workers=4
   ```
   - Phone installable APK: `app\build\outputs\apk\release\app-release.apk`
   - Google Play Console upload bundle: `app\build\outputs\bundle\release\app-release.aab`

---

## Step 3: Set Up Google AdMob & UMP Consent

Right now `core/ads/src/main/kotlin/com/arrowflow/core/ads/AdMobAdsManager.kt` uses Google's **sample test ad unit IDs**.

1. Go to **https://admob.google.com/** -> **Apps -> Add app** -> Android -> create your **ArrowFlow** app.
2. Copy your **AdMob App ID** (`ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY`).
3. Open `app/src/main/AndroidManifest.xml` and add inside `<application>`:
   ```xml
   <meta-data
       android:name="com.google.android.gms.ads.APPLICATION_ID"
       android:value="ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY" />
   ```
4. In AdMob Console -> **Ad units**, create 3 units:
   - **Interstitial**
   - **Rewarded**
   - **Banner** (Adaptive)
5. Update `AdMobAdsManager.kt` (keep Google's `TEST_*_AD_UNIT_ID` values for debug builds via `BuildConfig.DEBUG`, and supply your 3 live release unit IDs for release builds).
6. In AdMob Console -> **Privacy & messaging**, create and publish a **GDPR** (and US/region if applicable) consent message so Google **UMP** (`UserMessagingPlatform`) serves the real form when `AdMobAdsManager.updateConsent(...)` runs.

---

## Step 4: Set Up Google Play Console & In-App Billing (IAP)

1. Go to **Google Play Console** -> **Create app** (`com.arrowflow.app`).
2. Upload your signed `app-release.aab` to an **Internal testing** track first and save/publish the internal release (Play Billing requires an uploaded bundle with `BILLING` permission before product SKUs activate).
3. Go to **Monetize with Play -> Products -> In-app products** and create these exact **5 Product IDs** matching `core/billing/src/main/kotlin/com/arrowflow/core/billing/BillingModels.kt`:
   | Product ID | Type | Purpose |
   |---|---|---|
   | `remove_ads` | One-time (non-consumable) | Permanently disables interstitials & banners |
   | `starter_pack` | One-time (non-consumable) | Unlocks Midnight theme + starter hints/undos |
   | `theme_pack` | One-time (non-consumable) | Unlocks cosmetic board themes |
   | `hint_pack_small` | Consumable | Grants 5 hints |
   | `undo_pack_small` | Consumable | Grants 5 undos |
4. Set India (`INR`) + global pricing tiers for each SKU and set status to **Active**.
5. For server purchase verification (`/v1/billing/verify`):
   - Link your Play Console project to a Google Cloud project (**Setup -> API access**).
   - Enable **Google Play Android Developer API** in GCP.
   - Grant a backend service account **View financial data** / **Manage orders** permissions so the Ktor server can validate `purchaseToken` receipts and detect voided/refunded purchases.

---

## Step 5: Set Up Firebase (Auth, Play Integrity, Analytics, Remote Config)

1. Go to **https://console.firebase.google.com/** -> **Add project**.
2. Add an Android app with package name `com.arrowflow.app`.
3. Add both your **Debug SHA-1** and **Release Upload Key SHA-1/SHA-256** (get them with `keytool -list -v -keystore <your.jks>` and from Play App Signing Console).
4. Download `google-services.json` and place it in `app/google-services.json` (gitignored if private, or restricted API key).
5. In Firebase Console:
   - **Authentication -> Sign-in method**: enable **Anonymous** and **Google** (matches profile/sync flows).
   - **App Check / Google Play Integrity**: in Google Cloud Console, enable **Google Play Integrity API** for your project and link it in Play Console (**App integrity**).
   - **Remote Config**: optionally publish matching keys from `core/analytics` (`interstitialCooldownSec`, `adsKillSwitch`, `iapKillSwitch`, `leaderboardKillSwitch`, `livesCount`, `starterPackTriggerLevel`, etc.).

---

## Step 6: Run or Deploy the Ktor Backend (`:server`)

Full operations details also live in `docs/runbook.md`.

### Option A: Local Testing with Docker Compose
1. Start **Docker Desktop**.
2. From the repo `server/` directory:
   ```powershell
   cd server
   docker compose up --build
   ```
3. Verify health endpoints:
   - `http://localhost:8080/health`
   - `http://localhost:8080/ready`
4. To test Android emulator against your PC's local server, set `ArrowFlowApiClient.DEFAULT_BASE_URL` (for debug builds) to `http://10.0.2.2:8080`. For a physical phone on Wi-Fi, use `http://<YOUR_PC_LAN_IP>:8080`.

### Option B: Production Deployment on Google Cloud Run
1. Provision in Google Cloud (`asia-south1` recommended for India low latency):
   - **Cloud SQL (PostgreSQL 16)**
   - **Memorystore (Redis 7)**
2. Store secrets in **GCP Secret Manager**:
   - `arrowflow-daily-salt` (64+ char random string; only rotate alongside `ARROWFLOW_GENERATOR_VERSION` bump)
   - `arrowflow-db-url`, `arrowflow-db-user`, `arrowflow-db-password`
   - `arrowflow-redis-url`
3. Deploy using `server/infra/deploy_cloud_run.sh`:
   ```bash
   export GCP_PROJECT_ID=your-gcp-project
   export GCP_REGION=asia-south1
   bash server/infra/deploy_cloud_run.sh
   ```
4. Copy the resulting Cloud Run HTTPS URL and replace `DEFAULT_BASE_URL = "https://api.arrowflow.example"` in:
   - `core/data/src/main/kotlin/com/arrowflow/core/data/remote/ArrowFlowApiClient.kt`
5. Rebuild your release APK / AAB cleanly after updating `DEFAULT_BASE_URL`.

---

## Step 7: Optional Emulator Setup on Windows (if Testing Without a Phone)

Right now this PC has Android SDK platform/build tools installed under `C:\Users\prate\AppData\Local\Android\Sdk`, but no `emulator` or `system-images`.

1. Open **Android Studio -> Tools -> SDK Manager -> SDK Tools** and install **Android Emulator**.
2. Open **Tools -> Device Manager -> Create Virtual Device** (e.g., Pixel 7, API 35 x86_64 Google Play image).
3. Launch the emulator and run:
   ```powershell
   C:\Users\prate\AppData\Local\Android\Sdk\platform-tools\adb.exe install -r app\build\outputs\apk\debug\app-debug.apk
   ```
4. Once connected, you can also run instrumentation smoke tests:
   ```powershell
   $env:JAVA_HOME = "C:\Users\prate\.gradle\jdks\eclipse_adoptium-17-amd64-windows.2"
   $env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
   .\gradlew :e2e-tests:app-instrumented:connectedDebugAndroidTest -PincludeInstrumentedE2e=true --no-daemon --max-workers=4
   ```
