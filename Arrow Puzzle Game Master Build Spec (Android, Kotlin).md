# Arrow Puzzle Game: Master Build Spec (Android, Kotlin)

*Version 1.0 | Written for AI coding agents and the human product owner | Date: 1 Dec 2026*

**How to use this doc:** Every section is a work order. Agents should read Sections 1 to 4, then pick a workstream from Section 12, build it, and tick the matching boxes in Section 13. Where a choice is left open it is marked **DECISION**; take the default given unless the owner overrides it. Items marked **VERIFY** depend on facts that change (store policies, SDK versions, prices) and must be checked against official docs when work starts.

---

## 1. Product Summary

**Working title:** ArrowFlow (placeholder; run a trademark and Play Store name check before launch. Many titles already use the word Arrows).

**One-line pitch:** Tap arrows to slide them off the board, in the right order, without any arrow hitting another. Infinite procedurally generated levels, a shared daily challenge, global and friends leaderboards, offline-first, tiny APK.

**Platform:** Android only, native Kotlin, Android SDK, Jetpack Compose UI. minSdk 24. targetSdk must meet the current Google Play requirement (**VERIFY** at project start).

**Goals**

1. Fun in the first 10 seconds: no tutorial wall, learn by playing.
2. Unlimited fresh levels with a smooth, tunable difficulty curve, all generated and validated automatically.
3. A daily habit loop: daily challenge, streaks, leaderboard.
4. Monetization that does not destroy retention: rewarded ads first, light interstitials, ad-free purchase.
5. Small, fast, works offline, runs on 2 GB RAM low-end phones (important for the India market).

**Non-goals for v1:** iOS, real-time multiplayer, level editor for users, chat.

---

## 2. Market Research (as of Dec 2026)

Sources are named so they can be re-checked. Figures differ between trackers (AppMagic, Sensor Tower, SocialPeta), so treat them as directional and **VERIFY** before using in investor or budget decisions.

### 2.1 What happened

- The arrow-escape puzzle genre exploded in 2026. Arrows: Puzzle Escape (Lessmore, owned by Miniclip) is credited with originating and popularizing it. Early 2026 it was around 4M monthly downloads on a single platform (SocialPeta, Jan), jumped more than 300% month over month in April, and became the No.1 most downloaded mobile game globally in May (Sensor Tower), passing Block Blast.
- In June 2026 it stayed No.1 with roughly 25M to 29M monthly downloads depending on tracker (AppMagic, SocialPeta). Close followers: Amaze Go (formerly Arrows GO!, by Learnings/Oakever, about 20M to 23M) and Arrow Puzzle by Easybrain (about 16M).
- Arrow games were reported as about a quarter of all Puzzle-Sort downloads in April (Gamigion), and one tracker noted the genre's download peak was June, while IAP revenue kept rising afterwards (AppMagic via Mobilegamer.biz).
- India is a huge share: reports show a very large portion of installs for the newer arrow titles came from India (one title around 72% in May), and arrow puzzles moved up the India Q2 2026 app charts (Sensor Tower).

### 2.2 What it tells us

| Observation | Implication for us |
| --- | --- |
| Downloads were driven heavily by paid UA (ad count rose almost in line with downloads) while revenue per download is low; one leader's revenue dipped slightly while downloads rose | The genre is easy to install, hard to monetize. We must not count on big IAP. Ad revenue and retention are the main levers. |
| Top titles dominate brand-keyword search | A new entrant cannot win on generic keywords alone. Need a distinctive name and creatives, plus long-tail ASO (arrow, escape, logic, brain, daily puzzle). |
| Peak downloads passed mid-2026 | We are entering a maturing, crowded market. Differentiation matters more than being a clone. |
| Top APKs are large (roughly 65 to 128 MB on mirror sites) | A small APK (target under 25 MB) is a real advantage on low-end and low-storage devices. |
| India-heavy install base | Hindi and regional language support, low-RAM optimization, regional pricing, and UPI-friendly billing (Play handles it) matter. |
| Puzzle median lifetime revenue is strong in the AppMagic $1M study | Puzzle is still a viable category, but winners have live ops. Plan content cadence. |

### 2.3 Competitor snapshot

- **Arrows: Puzzle Escape (Miniclip/Lessmore):** category leader, huge UA, frequent updates.
- **Amaze Go (Learnings/Oakever):** fast follower, big downloads.
- **Arrow Puzzle (Easybrain):** strong in ad monetization know-how.
- **Long tail** (Arrowglide, Arrows Escape Maze and many more): minimalist clones with thousands of levels, tiny revenue. This is what a pure clone becomes.

### 2.4 Differentiation plan (pick at least 3 for v1)

1. **Daily Challenge with a real leaderboard and streaks** (many competitors lack a social layer).
2. **Skill scoring**: stars for zero mistakes, speed, and move efficiency, so good players have something to chase.
3. **Tiny, fast, offline-first** and playable on cheap phones.
4. **Themes and a calm aesthetic** (dark/light, color-blind safe palettes, haptics, soft audio).
5. **Handcrafted feel at scale**: generator tuned so levels have visible "aha" chains, not random noise.
6. **Regional localization** from day one (English, Hindi, plus 5 to 8 more).

### 2.5 Target KPIs (planning assumptions, not facts)

Casual puzzle planning targets: D1 retention 40%+, D7 15%+, D30 5%+; average session 6 to 10 min; 3 to 4 sessions per day; ad impressions per DAU 6 to 12; ad-free conversion 1 to 3% of users. Review after soft launch and replace with real data.

### 2.6 Research tasks for the product owner or a research agent

- Install the top 5 competitors; record onboarding length, first-ad timing, ad frequency, IAP prices, daily/streak features, number of taps to win in level 1, 10, 50, 200.
- Pull current store listings and ratings; mine 1-star reviews (common complaints: too many ads, unsolvable levels, crashes, lag).
- Check keyword difficulty for target ASO terms.
- Review competitor creatives in Meta/TikTok ad libraries to learn which hooks work.

---

## 3. Game Design Spec

### 3.1 Core rules

- The board is a W x H grid. Each **arrow** is an ordered path of adjacent cells (tail to head, length 2 to 12 typically). It can bend. The last segment defines the **head direction** (UP, DOWN, LEFT, RIGHT).
- **Tap an arrow:** it tries to escape. The head travels straight in the head direction until it leaves the board, and the body follows along the trail.
- **Escape check (the single most important rule):** the straight ray of cells from the cell after the head to the board edge must contain **no cell of any other arrow still on the board**. If clear, the arrow slides out and is removed. If blocked, it bumps, the player loses a life (heart), and the blocking arrow flashes.
- **Win:** all arrows removed. **Lose:** lives reach 0 (default 3; a rewarded ad can grant 1 more).
- **Help tools:** Hint (highlights a currently removable arrow) and Undo (reverts the last successful move). There is no shuffle (levels are fixed). Tools are earned and bought; see monetization.

### 3.2 Scoring and stars

- 3 stars: 0 mistakes. 2 stars: 1 mistake. 1 star: 2 mistakes or more.
- Daily score: see 7.1.

### 3.3 Game feel (non-negotiable)

- Slide animation 120 to 220 ms with easing; slight overshoot on bump; haptic tick on slide, stronger on bump; short satisfying sound; confetti on win.
- Zoom and pan for big boards, pinch to zoom, double-tap to fit.
- Colorblind-safe palette option, reduced motion option.

### 3.4 Level progression bands

| Band | Levels | Grid | Arrows | Notes |
| --- | --- | --- | --- | --- |
| Tutorial | 1 to 5 | 4x4 to 5x5 | 3 to 6 | Hand-authored, teaches tap, bump, lives |
| Easy | 6 to 40 | 6x6 to 8x8 | 6 to 20 | Short chains, wide free-move choice |
| Medium | 41 to 150 | 8x8 to 12x12 | 18 to 50 | Longer dependency chains |
| Hard | 151 to 400 | 12x12 to 18x18 | 45 to 120 | Narrow bottlenecks |
| Expert | 400+ | 16x16 to 24x24 | 100 to 250 | Deep chains, few free moves; every 10th level easier (breather) |

Pacing rule: every 5th level is slightly easier, every 10th a "boss" spike, so difficulty is a sawtooth with a rising trend, not a straight line.

---

## 4. Architecture Overview

### 4.1 Stack

- **Language/UI:** Kotlin, Jetpack Compose (Material 3), Compose Canvas for the board. Profile on a low-end device; if below 60 fps with 250 arrows, fall back to a custom `SurfaceView`/`TextureView` renderer behind the same interface. **DECISION default:** Compose Canvas first.
- **Architecture pattern:** MVI/unidirectional data flow, `ViewModel` + `StateFlow`, Kotlin Coroutines/Flow.
- **DI:** Hilt. **Local DB:** Room. **Settings:** DataStore. **Network:** Retrofit/OkHttp or Ktor client with kotlinx.serialization. **Background:** WorkManager.
- **Firebase (client):** Anonymous Auth + optional Google sign-in (Credential Manager / Play Games Services), Remote Config, Analytics, Crashlytics, FCM, App Check / Play Integrity.
- **Ads:** AdMob with mediation (**DECISION default:** AdMob first, add mediation partners later). **Billing:** Google Play Billing Library (latest). **Consent:** Google UMP SDK.
- **Backend:** Kotlin **Ktor** on Google Cloud Run, PostgreSQL (Cloud SQL) + Redis (Memorystore, sorted sets for leaderboards). **DECISION default.** Cheaper MVP alternative: Firebase Firestore + Cloud Functions, or Play Games Services leaderboards only for the all-time board.
- **Shared logic:** the game engine and level generator live in a pure-Kotlin module with **no Android dependencies**, compiled for both the Android app and the JVM backend. This guarantees identical results for generation and for server-side replay validation.

### 4.2 Repository layout (Gradle multi-module)

```
arrowflow/
  build-logic/              # convention plugins
  gradle/libs.versions.toml # version catalog, pin all versions here
  app/                      # Android application, navigation, DI wiring
  core/engine/              # PURE KOTLIN: board model, rules, move validation, replay
  core/levelgen/            # PURE KOTLIN: seeded generator, difficulty scoring, validator
  core/common/              # utils, result types, dispatchers
  core/data/                # repositories, Room, DataStore, network clients
  core/ads/                 # ad abstraction + AdMob impl + fake impl for tests
  core/billing/             # billing abstraction + Play impl + fake impl
  core/analytics/           # event wrapper + Firebase impl
  core/designsystem/        # theme, colors, typography, components
  feature/home/  feature/game/  feature/daily/  feature/leaderboard/
  feature/shop/  feature/settings/  feature/onboarding/
  server/                   # Ktor backend (depends on core/engine, core/levelgen)
  tools/levelbake/          # CLI: bake/validate levels, print difficulty stats
  docs/
```

Rules: feature modules depend on core modules only, never on each other. `core/engine` and `core/levelgen` must not import `android.*`. Enforce with a dependency check in CI.

### 4.3 Key domain model (core/engine)

```kotlin
enum class Dir { UP, DOWN, LEFT, RIGHT }
data class Cell(val x: Int, val y: Int)
data class Arrow(val id: Int, val cells: List<Cell> /* tail..head */, val dir: Dir)
data class Level(val id: String, val seed: Long, val width: Int, val height: Int,
                 val arrows: List<Arrow>, val meta: LevelMeta)
data class LevelMeta(val difficulty: Float, val chainDepth: Int, val minFreeMoves: Int,
                     val avgFreeMoves: Float, val generatorVersion: Int)
sealed interface MoveResult { object Escaped; data class Blocked(val by: Int) }
class GameState(level: Level) {
  fun tap(arrowId: Int): MoveResult   // pure, deterministic
  fun removable(): Set<Int>           // arrows whose ray is clear now
  fun isWon(): Boolean
  fun undo(): Boolean
}
```

Performance: keep an occupancy grid (`IntArray`, arrowId or -1) so the ray check is O(distance to edge). Maintain a dependency graph for fast `removable()`.

### 4.4 App flow

Splash, then (first run: 3 hand-made tutorial levels, consent dialog), then Home (Play, Daily, Leaderboard, Shop, Settings), then Game, then Result dialog (stars, next, replay, double reward via ad), then back.

### 4.5 Local persistence (Room)

`progress(levelIndex, bestStars, bestMistakes, bestTimeMs, completedAt)`, `inventory(hints, undos, lives, coins)`, `daily_results(dateUtc, score, status, syncedAt)`, `pending_submissions(id, payloadJson, createdAt, attempts)` (offline queue), settings in DataStore. All progress syncs to the cloud (6.5) so reinstall or device change keeps it.

### 4.6 Performance and size budgets

- APK/AAB download under 25 MB. Cold start under 1.5 s on a 2 GB RAM device. 60 fps (at least 45 on lowest tier) with 250 arrows. Memory under 200 MB. Use R8, resource shrinking, vector assets, WebP, small OGG audio.
- Baseline Profiles and Macrobenchmark for startup and scrolling.

---

## 5. Procedural Level Generation

### 5.1 Principles

1. **Solvable by construction**, never by luck. Every generated level is provably winnable.
2. **Deterministic:** `(generatorVersion, seed, difficultyParams)` always produces the same level on every device and on the server. Use a self-implemented PRNG (SplitMix64 or PCG32), not `java.util.Random` or the default `kotlin.random.Random`, so results never depend on platform versions.
3. **Difficulty is measured, not guessed.** A scorer computes metrics from the finished level and the generator retries until the score lands in the target band.
4. **Level N is the same for everyone**, derived from `seed = hash("main", N)`. Infinite levels, tiny storage.

### 5.2 Core algorithm (reverse construction)

A level is winnable if there exists an order where each arrow's escape ray is free of remaining arrows at its turn. Build the level in the **reverse** of that order:

```
placed = []                      // arrows, in placement order
repeat until target arrow count reached or attempts exhausted:
    pick a random free start cell and a random path length L in [Lmin, Lmax]
    grow a self-avoiding path through FREE cells (random walk with turn probability p_turn)
    head direction = direction of last segment
    ray = cells from head+dir to board edge in head direction
    ACCEPT only if ray contains NO cell of any arrow already in placed
         (cells of later arrows may block it, which is fine)
    if accepted: place the arrow, append to placed
solution order = reverse(placed)    // last placed escapes first
```

Why it works: when the last-placed arrow escapes first, its ray avoids all earlier arrows by the acceptance rule. Removing it only frees space, so the second-to-last is clear against the remaining earlier ones, and so on. The result is acyclic by construction.

**Density:** keep adding until the fill ratio (covered cells / total cells) reaches the band target (e.g., 55% to 80%). Higher density means more blockers and harder levels. Reject levels with large empty regions for visual balance.

### 5.3 Dependency graph and metrics

Build a graph: edge `A -> B` if arrow A's ray crosses a cell of B (A needs B gone first). The graph is a DAG. Compute:

- **chainDepth:** longest path in the DAG (how many sequential unlocks).
- **freeMovesCurve:** simulate the removal process; at each step count removable arrows. `minFreeMoves` is the bottleneck (low = harder, fewer safe choices), `avgFreeMoves` is the average.
- **trapScore:** arrows that look removable (short ray, near gap) but are blocked by a distant arrow, or whose ray crosses 3+ others. Higher means more mistake bait.
- **solutionCount (estimate):** number of distinct valid orders, sampled (the full count is exponential). Fewer is harder.
- **boardArea and arrowCount** for visual complexity.

**Difficulty score (0 to 100), tunable via Remote Config:**

```
D = w1*norm(chainDepth) + w2*(1 - norm(minFreeMoves)) + w3*(1 - norm(avgFreeMoves))
  + w4*norm(trapScore) + w5*norm(arrowCount) + w6*norm(density)
```

Start with `w = [0.30, 0.20, 0.10, 0.15, 0.15, 0.10]` and calibrate (5.6).

### 5.4 Difficulty control loop

```
fun generate(levelIndex): Level {
  target = curve(levelIndex)                // grid size, count, density, target D +/- tolerance
  for attempt in 0 until MAX_ATTEMPTS:      // e.g. 200
     level = construct(seed = hash(levelIndex, attempt), params)
     if validate(level) && abs(score(level) - target.D) <= tol: return level
  return bestSoFar                           // never fail; log a metric
}
```

The attempt number is part of the derivation, so the result stays deterministic. Store `generatorVersion`; **never change generator output for a released version.** New behavior means a new version, used for new levels only.

### 5.5 Difficulty levers

| Lever | Easier | Harder |
| --- | --- | --- |
| Grid size and arrow count | small | large |
| Density | 50% | 80%+ |
| Path length / bends | short, straight | long, many bends (long arrows block more cells) |
| Chain depth bias | mostly independent arrows | forced chains (see note below) |
| Direction mix | most point outward | many point across the board, so rays are long |
| Bottleneck | many removable at start | only 1 or 2 removable at start |

**Making chains deeper:** the acceptance rule forbids hitting earlier arrows, so depth comes from *later* arrows lying on *earlier* arrows' rays. Bias placement toward start cells and bodies that sit in the rays of already-placed arrows. Track an "in-ray count" per free cell and sample cells weighted by it.

### 5.6 Validation and QA pipeline (offline tool `levelbake`)

For every generated level run:

1. **Solver check:** replay the stored solution order with the engine; must reach win with 0 mistakes.
2. **Independent solver:** a greedy solver (always remove any removable arrow) must also win. Because the graph is a DAG, greedy always succeeds; if not, the engine or generator has a bug. Fail the build.
3. **Rule fuzz:** property-based tests (Kotest or jqwik): for 100k random seeds, generation is deterministic, solvable, within bounds, no overlapping cells, no arrow leaving the board, no zero-length arrows.
4. **Difficulty calibration:** generate 1,000 levels per band; print histograms of D, chainDepth, minFreeMoves. Ensure bands barely overlap and the curve is a sawtooth with a rising trend.
5. **Human playtest calibration:** instrument real play (completion rate, mistakes, time, quits) per level; compare to predicted D. Fit the weights (simple regression) from soft-launch data and ship updated weights via Remote Config (applies to a new `generatorVersion`, not to existing levels).
6. **Uniqueness and variety:** hash arrow layouts to avoid duplicates; avoid repeating the same silhouette in consecutive levels.
7. **Aesthetics filter:** reject levels with large empty corners or one giant arrow.
8. **Performance check:** generation under 50 ms for medium, under 300 ms for expert on a low-end device; generate on a background dispatcher and prefetch the next 3 levels.

**Bundled offline pack:** also bake levels 1 to 100 into the APK (JSON, a few hundred KB) so the first session needs no computation and tutorial levels can be hand-tuned. Beyond that, generate on device.

### 5.7 Special level ideas (v1.1+)

Blocker cells (walls), one-way gates, timed levels, "clear within N moves", symmetric levels, seasonal shapes (a heart, a tree) by constraining the occupancy mask.

---

## 6. Backend, Leaderboards, Accounts

### 6.1 Accounts

Anonymous Firebase Auth on first launch (zero friction). Optional upgrade to Google Sign-In to keep progress across devices. The server verifies the Firebase ID token and a Play Integrity token on score submission.

### 6.2 API (REST/JSON, versioned `/v1`)

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/v1/daily/today` | Today's seed, date, difficulty tag, `generatorVersion`, server time |
| POST | `/v1/daily/submit` | Submit replay for today's challenge |
| GET | `/v1/leaderboard/daily?date=&scope=global,country,friends&limit=&around=me` | Daily board |
| GET | `/v1/leaderboard/alltime?scope=` | All-time stars board |
| POST | `/v1/progress/sync` | Upload/merge progress |
| GET | `/v1/progress` | Download progress |
| POST | `/v1/profile` | Set display name, avatar, country |
| POST | `/v1/billing/verify` | Verify purchase tokens server-side (Play Developer API), grant entitlements |
| GET | `/v1/config` | Optional server flags beyond Remote Config |

### 6.3 Data model (PostgreSQL)

```
users(id, firebase_uid, display_name, avatar_id, country, created_at, banned bool)
daily_challenges(date_utc PK, seed, difficulty_tag, generator_version, par_moves, par_time_ms)
daily_scores(date_utc, user_id, score, mistakes, moves, time_ms, replay_hash, submitted_at, PK(date_utc,user_id))
all_time(user_id PK, total_stars, levels_completed, best_streak, updated_at)
friends(user_id, friend_id, created_at)
purchases(id, user_id, product_id, purchase_token, state, granted_at)
```

Redis: `lb:daily:{date}` sorted set (member = userId, score = daily score), `lb:alltime` sorted set, TTL on daily sets 35 days. Postgres is the source of truth; Redis is rebuildable.

### 6.4 Anti-cheat

- The client submits a **replay log**: a list of `(tMs, arrowId)` taps. The server regenerates the level from `seed`, replays with the shared engine, and computes mistakes, moves, and time itself. The client never sends a trusted score.
- Plausibility: minimum 120 ms between taps, total time at least a physical lower bound, tap sequence consistent with legal state.
- Rate limits per user and IP, Play Integrity verdict required, App Check on Firebase calls, replay hash stored, one ranked submission per user per day (the first valid one counts, to prevent reroll abuse).
- Report flow and a server-side ban list; shadow-ban suspicious accounts from public boards.

### 6.5 Offline behavior

Play works fully offline. The daily challenge requires one successful fetch of that day's seed (cache it; tomorrow's seed can be prefetched on Wi-Fi). Submissions queue in `pending_submissions` and retry with WorkManager while the submission window (24 h after day end) is open. Progress sync merges by max (stars, level) and treats inventory as events (deltas), not absolute values, to avoid overwrite loss.

### 6.6 Hosting and cost

Cloud Run scales to zero; smallest Redis and Postgres tiers. Budget alerts at fixed thresholds. Add a short cache (60 s) on read-only leaderboard endpoints.

---

## 7. Daily Challenge, Streaks, Social

### 7.1 Daily challenge

- One level for everyone per UTC date. Seed = `hash("daily", yyyy-mm-dd, secretSalt)` generated by the server ahead of time (so players cannot precompute tomorrow). The server publishes `par_moves` and `par_time`.
- **Difficulty by weekday:** Mon easy, Tue/Wed medium, Thu/Fri hard, Sat expert, Sun big-board showcase. Tunable by Remote Config.
- Show a local countdown to the next challenge; trust server time from `/daily/today`, never the device clock.
- **One attempt for ranking**, unlimited unranked practice replays afterwards.
- Daily score (server-computed): `score = 1000 - 40*mistakes - timePenalty + perfectBonus(150)`, where `timePenalty = min(400, max(0, (time - par_time)/par_time * 100))`. Ties broken by earlier submission.

### 7.2 Streaks and rewards

Daily streak counter, streak freeze (earnable, or via rewarded ad), milestone rewards at 3, 7, 14, 30, 100 days (hints, themes, avatar frames). Calendar view with a trophy for each completed day.

### 7.3 Leaderboards

- Tabs: Today (Global), Today (Country), Friends, All-Time Stars. Show the top 50 plus "around me" rows.
- Friends: simple friend code or share-link invite (deep link). No contact upload in v1 (privacy).
- Display names pass a profanity filter and are reportable. Country from locale or user choice, not GPS.
- Weekly board with rewards for the top 10% as a mid-term retention loop.

### 7.4 Notifications

Opt-in FCM or local notifications: daily challenge ready, streak at risk (evening, local time), comeback after 3 days. Cap at 1 per day; ask for the Android 13+ notification permission after the first win, not at launch.

---

## 8. Monetization Strategy

### 8.1 Model: hybrid-casual (ads first, IAP and subscription second)

Because the genre earns low revenue per download and has a very India-heavy audience, the revenue engine is **ad impressions at scale, protected by retention**, with a thin premium layer for people who dislike ads.

### 8.2 Ad placements (AdMob + mediation)

| Format | Where | Rules |
| --- | --- | --- |
| **Rewarded video** (player chooses) | Get a hint, undo, extra life after failing, 2x reward on the result screen, streak freeze, theme preview | Always opt-in, never blocks progress; main revenue source and best for retention |
| **Interstitial** | Between levels | None before level 6; at most 1 per 3 levels with a minimum 90 s gap; never after a loss; never in the first session; skipped for payers. Tune via Remote Config A/B tests |
| **Banner (adaptive)** | Home and result screens only, never over the board | Optional; test whether it hurts retention |
| **Native ad** | Level-complete dialog or shop | Optional, later |

No app-open ads in v1 (high uninstall risk). Honor consent and children's rules (Section 10).

### 8.3 In-app purchases (Play Billing)

| Product | Type | Idea |
| --- | --- | --- |
| Remove Ads | Non-consumable | Removes interstitials and banners; rewarded ads stay optional for bonuses. Core payer product |
| Starter Pack | One-time, shown after level \~10 | Hints + undos + theme + remove ads at a discount |
| Hint / Undo packs | Consumable | Small impulse buys |
| Theme packs | Non-consumable | Cosmetic only, no gameplay advantage |
| **Arrow Pass (subscription)** | Weekly / monthly / annual | Ad-free, bonus extra life daily, exclusive themes, weekly coins. Use a free trial; show clear cancel info |

**Regional pricing:** use Play price templates per country; India and similar markets need much lower price points (**VERIFY** current Play price rules). Play handles UPI and carrier billing automatically where available.

### 8.4 Economy design

Soft currency (coins) earned by winning levels, daily rewards, and ads; spent on hints, undo, and themes. One currency in v1. Hint cost must be low enough that a free player can finish roughly one hard level per day with hints without paying. Do **not** make levels unwinnable without paying (bad reviews and policy risk).

### 8.5 Monetization KPIs and experiments

Track ARPDAU, ad impressions per DAU, rewarded opt-in rate (target 25 to 40% of DAU), effect of interstitials on D1/D7, IAP conversion, subscription trial-to-paid. Run Remote Config + Firebase A/B tests on: interstitial start level, frequency, hint price, starter pack timing, banner on/off.

### 8.6 Ethics and policy

No dark patterns, no fake countdown pressure, no misleading close buttons, ads clearly separated from game controls. The child-directed decision is in Section 10.

---

## 9. Analytics, Live Ops, Growth

### 9.1 Event schema (Firebase Analytics; keep names stable)

`app_open`, `tutorial_step`, `level_start{level,band,D}`, `level_win{level,stars,mistakes,time_ms,hints}`, `level_fail{level,reason}`, `level_quit`, `hint_used`, `undo_used`, `ad_impression{format,placement}`, `rewarded_offered`, `rewarded_accepted`, `rewarded_completed`, `iap_view`, `iap_purchase`, `daily_start`, `daily_submit{score,rank}`, `streak_update`, `share_click`, `perf_frame_drop`. Build funnel dashboards for onboarding, level 1 to 50 drop-off, ad exposure, and purchase.

### 9.2 Remote Config keys (all tunable without a release)

Ad frequencies and gaps, interstitial start level, difficulty weights and curve, daily difficulty by weekday, hint price, lives count, feature flags, and kill switches for ads, IAP, and leaderboards.

### 9.3 Live ops cadence

Weekly: new daily-challenge themes, weekend events (double stars), seasonal themes (Diwali, Holi, Christmas, New Year). Monthly: a new feature or mode. Collect reviews and reply to them.

### 9.4 Growth

Share button (win screenshot or replay GIF with a deep link to the daily challenge), friend invites with rewards, ASO (title, keywords, 8 screenshots, short video), store listing experiments, soft launch in 2 to 3 smaller countries (include India early since it is the volume market) before scaling paid UA.

---

## 10. Things You Might Have Missed (Important)

1. **Legal/IP:** Arrow-escape is a generic mechanic, but do not copy any competitor's name, icon, art, sounds, or level layouts. Run a trademark search on the final name. Write your own privacy policy and terms.
2. **Privacy and consent:** Google UMP for GDPR/EEA/UK consent; India's DPDP Act applies to Indian users' personal data (**VERIFY** current rules); CCPA for US. Fill the Play Data Safety form accurately. If accounts exist, an in-app account deletion path and a web deletion link are required (**VERIFY** Play policy).
3. **Children:** Targeting under-13 triggers Play Families policy and COPPA restrictions (limited ad networks, no personalized ads). **DECISION default:** target 13+ general audience, not child-directed, with a neutral age screen; set the child-directed tag in AdMob correctly.
4. **Play policy compliance:** ads policy, billing policy, target API level deadline, 64-bit, AAB, Play App Signing, testing requirements for new developer accounts (closed test duration and tester count; **VERIFY** current), content rating questionnaire.
5. **Accessibility:** TalkBack labels, 48 dp touch targets, colorblind palettes, shapes not just colors, adjustable animation speed, haptics toggle, font scaling.
6. **Localization:** string resources for all text, RTL-safe layouts, plural rules, number formatting; ship English and Hindi first, then Spanish, Portuguese-BR, Indonesian, Turkish, Russian, Arabic, Japanese.
7. **Low-end devices:** test on 2 GB RAM / Android Go class devices, thermal throttling, battery use; offer a battery-saver visual mode.
8. **Crash/ANR hygiene:** Crashlytics, ANR rate under Play thresholds, StrictMode in debug, no main-thread generation.
9. **Save safety:** progress is never lost on process death; cloud sync with conflict resolution; restore after reinstall.
10. **Security:** R8 obfuscation, no secrets in the APK, server-side purchase verification, Play Integrity, signing keys backed up securely.
11. **Fraud/abuse:** leaderboard bots, farm accounts, rewarded-ad abuse; server-side caps.
12. **Support:** in-app feedback and support email; FAQ; bug report with device info (with consent).
13. **Backups:** Auto Backup rules for settings only; exclude tokens.
14. **Audio licensing:** royalty-free or original assets; keep license records.
15. **Genre risk:** the genre peaked in mid-2026; keep the design pivot-ready (the engine can support variants such as colored arrows, rotating arrows, cell obstacles).
16. **Team process:** CI (GitHub Actions), lint (ktlint/detekt), unit and UI tests, release train, feature flags, changelog, crash-free target 99.5%+.
17. **Open-source license compliance:** track third-party licenses and show an OSS licenses screen.
18. **Time trust:** never rely on the device clock for daily logic or rewards.

---

## 11. Non-Functional Requirements (summary)

- Stability: crash-free sessions at or above 99.5%, ANR under 0.3%.
- Performance: budgets in 4.6.
- Battery: no wake locks; animations stop when backgrounded.
- Network: all calls retried with backoff; the app works with zero connectivity.
- Testability: ads, billing, analytics, time, and RNG all behind interfaces with fakes.
- Observability: structured server logs, Cloud Monitoring alerts on 5xx, submission failure rate, Redis memory.

---

## 12. Work Breakdown for AI Agents

Each workstream lists scope, deliverables, and a **Definition of Done (DoD)**. Do them roughly in this order; items in the same phase can run in parallel.

### Phase 0: Foundations (Week 1)

**WS-0 Project skeleton.** Gradle multi-module, version catalog, convention plugins, Hilt, Compose theme, CI pipeline (build, lint, unit tests), detekt/ktlint, dependency rule check for the pure-Kotlin modules. DoD: `./gradlew build` and CI green; an empty app launches.

### Phase 1: Core game (Weeks 1 to 3)

**WS-1 Engine (`core/engine`).** Models, occupancy grid, tap/ray rule, undo, win/lose, replay runner, serialization. DoD: 100% unit coverage of rules; edge cases (bent arrows, edge exit, adjacent arrows, head on border) pass.

**WS-2 Level generator (`core/levelgen`).** Section 5 in full: seeded PRNG, metrics, difficulty scorer, control loop, `levelbake` CLI with a report. DoD: all items in 5.6 pass; generation time budgets met; a calibration report is committed.

**WS-3 Game UI (`feature/game`).** Canvas renderer, tap hit-testing for bent arrows, slide and bump animations, pan/zoom, hearts, hint, undo, win/lose dialogs, haptics, sounds. DoD: smooth on a low-end test device; accessibility checks; screenshot tests.

### Phase 2: Meta and data (Weeks 3 to 5)

**WS-4 Progression and persistence.** Level map/home, stars, inventory, Room, DataStore, onboarding with 3 hand-authored levels, settings (sound, haptics, theme, language, colorblind). DoD: process-death restore works; migrations tested.

**WS-5 Backend (`server`).** Ktor service, Postgres/Redis, the endpoints in 6.2, replay validation using the shared engine, Play Integrity check, rate limits, Docker, infrastructure scripts, OpenAPI file. DoD: integration tests (Testcontainers), load test at 500 submissions/sec, cheating replays rejected.

**WS-6 Daily challenge and leaderboards (app side).** Fetch, play, submit, offline queue, boards (6.x, 7.x), streaks, calendar, share link. DoD: works offline-then-online; the server score always overrides the client display.

### Phase 3: Money and polish (Weeks 5 to 7)

**WS-7 Ads + consent.** `AdsManager` interface, AdMob implementation, UMP, rewarded and interstitial rules via Remote Config, test ads in debug. DoD: all frequency rules covered by unit tests with a fake clock.

**WS-8 Billing + shop.** Play Billing, entitlements, restore purchases, server verification, subscription handling (grace, hold, cancel), shop UI, starter pack logic. DoD: all products purchasable in internal testing with license testers; refund and revoke handled.

**WS-9 Analytics and Remote Config.** Section 9 events and keys, debug view, A/B test hooks, kill switches.

**WS-10 Localization and accessibility pass.**

**WS-11 Performance, size, and stability pass.** Baseline profiles, R8, startup, memory, ANR, low-end device matrix.

### Phase 4: Release (Weeks 7 to 9)

**WS-12 Store readiness.** Listing assets, Data Safety, content rating, privacy policy, closed test, pre-launch report fixes, staged rollout plan (5% to 20% to 50% to 100%), crash and KPI monitoring dashboard.

**WS-13 Soft launch** in selected countries; review KPIs against 2.5; tune with Remote Config; decide go/no-go for global launch and UA spend.

### Working agreements for agents

- Small PRs, each with tests; no module boundary violations; no hard-coded strings or secrets; keep all tunables in Remote Config with local defaults.
- Never change released generator output (bump `generatorVersion` instead).
- Write KDoc on public APIs in `core/engine` and `core/levelgen`. Keep `docs/` updated (architecture, API, runbook).
- When a **VERIFY** item is hit, check official docs and record the finding in `docs/decisions.md`.

---

## 13. Master Verification Checklist

Tick every box with evidence (test name, screenshot, log, or dashboard link) before release.

### 13.1 Engine and rules

- [ ] Tapping an arrow with a clear ray removes it; a blocked ray causes a bump and loses one life
- [ ] Bent arrows: the body follows the head trail and exits fully; no overlap artifacts
- [ ] An arrow with its head on the border escapes immediately
- [ ] Undo restores state (and the documented rule for lives is followed)
- [ ] Win triggers when the last arrow leaves; lose triggers at 0 lives
- [ ] Hint always highlights a truly removable arrow
- [ ] Replaying any recorded game reproduces the identical result
- [ ] Engine module has no Android imports (CI check)

### 13.2 Level generation

- [ ] 100k random seeds: all solvable, deterministic, in bounds, no overlaps
- [ ] Greedy solver wins every generated level
- [ ] Same seed gives an identical level on device and server
- [ ] Difficulty bands calibrated; histogram report committed; sawtooth pacing visible
- [ ] Generation time within budget on a low-end device; no main-thread work
- [ ] Levels 1 to 100 baked and verified; tutorial levels hand-tuned
- [ ] No duplicate consecutive layouts; aesthetics filter works
- [ ] Generator version stored with each saved result

### 13.3 Gameplay UX

- [ ] First level playable within 10 s of launch; no forced long tutorial
- [ ] 60 fps (min 45) with 250 arrows on the lowest-tier test device
- [ ] Pinch zoom, pan, double-tap fit work; tap targets accurate on small arrows
- [ ] Haptics, sound, animations toggleable; reduced motion honored
- [ ] Colorblind palette verified; TalkBack labels present; 48 dp targets
- [ ] Rotation, foldable, and tablet layouts acceptable; back button and process death handled

### 13.4 Daily challenge and leaderboards

- [ ] Same level for all users on the same date; seed not guessable early
- [ ] One ranked attempt enforced; practice replays unranked
- [ ] Score computed by the server from the replay; tampered replay rejected
- [ ] Offline play then later submit works; the queue retries; window expiry handled
- [ ] Global, country, friends, and all-time boards render; the around-me row is correct
- [ ] Streak increments, freeze works, no double counting around midnight UTC or timezone changes
- [ ] Clock tampering on the device does not affect the daily date or rewards
- [ ] Profanity filter and report flow work

### 13.5 Backend and data

- [ ] All endpoints documented in OpenAPI and covered by integration tests
- [ ] Auth, Play Integrity, and rate limits verified; invalid tokens rejected
- [ ] Load test passed; autoscaling confirmed; monitoring and alerts set
- [ ] Redis rebuild from Postgres tested; backups and restore tested
- [ ] Cost alert configured
- [ ] Reinstall + sign-in restores progress and inventory
- [ ] Conflict merge tested with two devices
- [ ] Room migrations tested

### 13.6 Monetization

- [ ] Rewarded ads grant rewards only on completion; failed or no-fill handled gracefully
- [ ] Interstitial rules: none before level 6, cooldown honored, none after a loss, none for payers
- [ ] Consent flow (UMP) shown where required; ads respect consent and age settings
- [ ] Banner never overlaps game controls
- [ ] All IAP products purchasable, restore works, refunds revoke entitlement, server verification works
- [ ] Subscription trial, renewal, cancel, grace period, and account hold tested
- [ ] Regional prices set; price display uses localized strings
- [ ] A free player can progress without paying; no unwinnable paywalls
- [ ] Kill switches in Remote Config tested

### 13.7 Analytics and live ops

- [ ] Every event in 9.1 fires with correct params (verified in DebugView)
- [ ] Funnels and retention dashboards exist
- [ ] Remote Config changes take effect without an update; defaults work offline
- [ ] A/B test for interstitial frequency configured

### 13.8 Quality, security, compliance

- [ ] Crash-free sessions 99.5%+ in internal and closed tests; ANR below Play thresholds
- [ ] APK/AAB size under target; cold start under 1.5 s on a low-end device
- [ ] Memory and battery profiles acceptable; no leaks (LeakCanary clean)
- [ ] R8 release build tested end to end (not only debug)
- [ ] No secrets in the repo or APK; signing keys backed up; Play App Signing enabled
- [ ] Privacy policy URL live; Data Safety form matches actual SDK behavior
- [ ] Account deletion path (in-app and web) works if accounts exist
- [ ] Content rating, target audience, and ads declaration completed
- [ ] Target API level, 64-bit, and AAB requirements satisfied (VERIFY current rules)
- [ ] Open-source licenses screen present; asset licenses recorded
- [ ] Localization: English and Hindi complete; pseudo-locale and RTL smoke test passed
- [ ] Play Console pre-launch report reviewed and clean

### 13.9 Release gate

- [ ] Closed test completed with the required testers and duration; feedback addressed
- [ ] Staged rollout plan and rollback plan written
- [ ] Soft launch KPIs reviewed against 2.5 (D1, D7, session length, ARPDAU, crash-free)
- [ ] Go/no-go recorded by the product owner

---

## 14. Risks and Mitigations

| Risk | Likelihood | Mitigation |
| --- | --- | --- |
| Market saturation; clones everywhere | High | Differentiate via the daily social loop, scoring depth, small size, localization; keep UA budget modest until retention proves out |
| Low revenue per user (genre trend) | High | Ad-first economy, subscription for ad-free, track ARPDAU early, avoid heavy UA spend before LTV is known |
| Levels feel random or unfair | Medium | Calibrated difficulty metrics, playtest data loop, sawtooth pacing, generous hints |
| Cheating on leaderboards | Medium | Server replay validation, Integrity checks, one ranked attempt |
| Ad frequency drives uninstalls | Medium | Rewarded-first, conservative interstitials, A/B tests, kill switch |
| Policy rejection (ads, privacy, kids) | Medium | Complete Section 10 before submission; accurate Data Safety |
| Performance on low-end phones | Medium | Early device testing, renderer fallback plan, budgets in CI |
| Genre fad fades | Medium | Engine supports new variants; build live ops and community, not just levels |

---

## 15. Open Decisions for the Owner (defaults pre-chosen)

1. App name and branding (default: ArrowFlow placeholder).
2. Backend: Ktor + Cloud Run + Postgres/Redis (default) vs a Firebase-only MVP.
3. Child-directed or general audience (default: 13+ general).
4. Ad mediation partner(s) beyond AdMob.
5. Languages for launch (default: English, Hindi).
6. Subscription at v1 or v1.1 (default: v1.1, after Remove Ads proves demand).
7. Soft-launch geography (default: three smaller markets including India).
