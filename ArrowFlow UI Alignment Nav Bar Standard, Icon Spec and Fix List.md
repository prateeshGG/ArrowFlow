# ArrowFlow UI Alignment: Nav Bar Standard, Icon Spec and Fix List

*Version 1.0 | 2 Dec 2026 | For AI coding agents | Supersedes the Bottom tab bar row in the Design System (Short) doc*

**Why this doc exists:** the app UI does not match the reference screens. Causes found by auditing the repo `prateeshGG/ArrowFlow` (static code review; the app was not run): (1) the reference images disagree with each other, especially the bottom navigation bar (6 different styles); (2) the app uses a stock Material 3 navigation bar with a solid pill and stock Material icons; (3) the dotted paper background is defined but never drawn; (4) several reference screens are missing or only partly built.

**Decision from the owner:** the reference image `daily challenge offline.png` is the **canonical look**. Where any other reference image differs (especially its bottom nav bar), the offline screen wins.

**Priority order:** (1) this doc, (2) the Design System (Short) doc, (3) the Master Build Spec, (4) reference images. Images are for mood, layout and spacing only; never copy text, board geometry, phone bezels or their nav bars.

---

## 1. Canonical Bottom Navigation Bar

### 1.1 Visual spec (taken from the offline reference)

| Property | Value |
| --- | --- |
| Tabs | 4: Home, Daily, Ranks, Shop. **No fifth tab.** Profile opens from an avatar button in the top bar of Home |
| Bar background | `#FBF7F2` (same as screen background; reference sample `#FBF5F1`) with **no tonal elevation and no shadow** |
| Top border | 2 dp line, `#D9CBC2`, full width |
| Height | 72 dp plus the bottom system inset |
| Icon | 32 dp illustrated icon (Section 2), two variants per tab: normal and selected |
| Label | Fredoka SemiBold 14 sp, one line, 4 dp below the icon |
| Unselected | icon in normal variant; label ink `#4B3437` (reference sample `#4E3033`) |
| Selected | icon in selected variant (teal outline and teal-tinted fills); label teal `#215359`; icon scales to 1.08 over 120 ms |
| Indicator | **None.** No pill, no filled block, no underline. Selection is shown only by icon variant, label color and scale |
| Touch target | each tab at least 48 dp wide and the full 72 dp tall; tabs share the width equally |
| Badge | optional 10 dp red dot (`#EF5350`) at the icon's top right; used on Daily when today's challenge is not yet played |
| Haptic | light tick on tab change |
| Accessibility | role Tab, content description is the label, selected state announced |

### 1.2 Behavior

- Visible only on the four top-level screens: Home, Daily, Ranks, Shop. Hidden on the game screen, onboarding, popups, sheets, Settings, Profile, and any detail screen.
- Tapping the selected tab scrolls that screen to top. Tapping another tab uses `launchSingleTop`, `restoreState` and `saveState`.
- The bar does not draw the dotted background (the dots end above the border).

### 1.3 Implementation notes (Compose)

- Replace the current `ArrowFlowBottomNav` in `core/designsystem` (`GlassSurface.kt`). Either keep Material 3 `NavigationBar` with `containerColor = bg`, `tonalElevation = 0.dp`, `indicatorColor = Color.Transparent`, or build a `Row` with `Modifier.selectable(role = Role.Tab)`. The second option is simpler and gives full control.
- Do **not** tint the icons: they are two-color illustrated vectors. Pick the normal or selected drawable (`ic_nav_home` and `ic_nav_home_selected`, and so on).
- Remove `ArrowFlowNavTab.SETTINGS` from the bar's item list (keep the enum value only if other code needs it) and add an avatar button to the Home top bar for Profile.
- Keep `GameTokens.Sizes.bottomTabBarHeight` as 72 dp.
- Update the screenshot test for the bar in light theme, Midnight theme and 130% font scale.

### 1.4 Reference images to ignore for nav bars

Ignore the nav bar in every reference image except `daily challenge offline.png`. The other bars are: filled teal block (leaderboard), floating pill bars (levels, shop, themes), five tabs (profile), and plain icons in a phone frame (home).

---

## 2. Illustrated Icon Set

The app currently uses about 40 stock Material Rounded icons and no custom vectors. The references use illustrated, outlined, pastel icons. Create a custom set.

### 2.1 Style rules

- Artboard 48 x 48 units, shown at 24 to 40 dp. Export as SVG, convert to Android `VectorDrawable` XML (`res/drawable/ic_*.xml`). No raster images.
- Outline: 2 to 2.5 units, color ink brown `#4B3437`, round caps and joins.
- Fills: flat pastel from the app palette (coral `#FF7E67`, amber `#F8AE50`, teal `#62B0A8`, blue `#3C6E9F`, violet `#9A62B0`, cream `#FFF3E0`, sand `#E9D5C0`). One small white highlight allowed. No gradients, no drop shadows inside the icon.
- Selected nav variants: outline `#215359` with teal fills; all other icons have one state.
- Keep silhouettes simple so they read at 24 dp. Consistent corner radius and stroke across the set.
- Naming: `ic_nav_home`, `ic_nav_home_selected`, `ic_heart`, and so on, all lowercase snake case.

### 2.2 Required icons

| Group | Icons |
| --- | --- |
| Navigation (normal and selected) | house, calendar with a star, trophy, shop awning |
| HUD | heart full, heart empty, coin, flame (streak), star full, star empty, pause, settings gear, hint lightbulb, undo arrow, skip, shield (streak shield), crown (challenge) |
| Rewards | play-for-reward triangle in a rounded square, gift box, treasure chest (closed and open), coin pile |
| States | cloud-off, upload pending (arrow into tray), lock, checkmark circle, warning triangle, retry circular arrow |
| Social | share, copy link, podium, friends (two heads), avatar placeholder |
| Screens | missions clipboard, calendar page, medal ribbon (achievements), palette (themes), globe (language), bell (notifications) |

Target: about 40 SVGs in one folder `design/icons/svg/`, plus the generated drawables. Add a preview sheet `design/icons/preview.png` showing every icon at 24, 32 and 48 dp on the cream background.

---

## 3. Paper Background (dotted grid)

The token `gridDot` exists in the theme but no screen draws it. Add it.

- Create `PaperBackground` in `core/designsystem`: fills the screen with the background color and draws dots on a 24 dp grid, dot radius 1.5 dp, color `gridDot` (`#142F2A2A`, about 8% ink). Draw once with `drawWithCache` or a tiled bitmap; it must not cost frames.
- Use it behind every full screen (Home, Levels, Daily, Ranks, Shop, Settings, Profile, Missions, Streak, game screen). Popups and sheets sit on top and do not repeat the dots.
- Midnight and other themes use their own `gridDot` color.

---

## 4. Component Alignment (from the offline reference)

Sampled colors are from the reference image and are targets, not law; keep text contrast at 4.5:1 for normal text and 3:1 for large text.

| Element | Spec |
| --- | --- |
| Screen title | Fredoka Bold 32 sp, centered, ink `#4B3437` |
| Top banner (offline) | full width, amber `#FECB79`, brown text `#6B3F0B` 16 sp, one line, 48 dp tall, below the system status bar |
| Chip (pending upload) | pill, 36 dp, amber outline 2 dp, light amber fill, upload icon plus text |
| Card | white fill, 2 dp border `#D9CBC2`, radius 24 dp, elevation-1, 16 dp padding |
| Primary button | pill, 56 dp, teal fill `#4FA59C` (reference `#67ADAC`), 4 dp darker lower edge (`#2E7E76`) for the lip, white label 20 sp SemiBold with a thin dark-teal text outline `#215359`, leading icon; pressed: lip shrinks to 1 dp and button moves down 3 dp |
| Danger or retry button | same shape, coral `#FF7E67` (reference `#F98472`), lip `#D95F4A` |
| Reward button | same shape, amber `#F8AE50`, ink label, play icon |
| Empty state | illustrated icon about 120 dp, one line in `#816360` 18 sp SemiBold, one action button below |
| Board preview on cards | the real `ArrowBoard`, strictly on the grid, inside a rounded panel `#FFFDFB` with `#D9CBC2` border |

Check `CandyButton` and `GameCard` against this table and fix differences.

---

## 5. Reference Image Problems

| Image | Problem | Action |
| --- | --- | --- |
| `home.png`, `daily challenge leaderboard.png` | Show a phone bezel and device frame | Do not copy the frame. Regenerate or crop before sharing with agents |
| `levels.png`, `shop.png`, `themes.png`, `leaderboard.png`, `profile.png` | Their nav bars differ from the standard | Ignore their nav bars (Section 1.4) |
| ElevenLabs gameplay image (`...09_04_08.png`) | Overlapping arrows, double arrowheads | Style only; boards are always grid-aligned with no overlap |
| All images | Generated text may be wrong | Use the text from the app strings and spec, not the image |

---

## 6. Screen Coverage Matrix

Status is from code reading: **Exists** (composable found), **Partial** (found but differs, is embedded, or is incomplete), **Missing** (not found). Verify each by running the app.

| Reference | App location | Status | Action |
| --- | --- | --- | --- |
| splash screen | `OnboardingScreen` SplashContent | Exists | Match logo, loading bar, paper background |
| onboard age screen | AgeAndConsentContent | Exists | Match layout and buttons |
| level 1 gameplay (tutorial) | TutorialPlayContent | Exists | Match hand pointer and guide bubble |
| home | `HomeScreen` | Partial | Rebuild to reference layout; avatar button for Profile; remove embedded level map |
| levels | `HomeScreen` LevelMapContent | Partial | Move to its own Levels screen opened from Home |
| gameplay | `GameScreen` | Exists | Check HUD: hearts, centered level title, pause; Hint and Undo buttons with count badges |
| game paused | PausePopup | Exists | Match popup style |
| level complete | WinPopup | Exists | Match stars, rewards, double-reward button |
| out of hearts | OutOfHeartsPopup | Exists | Match |
| need a hint | NeedBoosterSheet | Exists | Match |
| challenge friend | ChallengeFriendPopup | Exists | Match share card |
| daily challenge leaderboard | `DailyScreen` plus leaderboard | Partial | Verify card, streak row and top 3 |
| **daily challenge offline** | `DailyScreen` | **Partial** | `pendingCount` exists in the view model but I found no offline banner, pending chip or offline empty state in the UI. **Build exactly like the reference (the owner's favorite)** |
| daily challenge complete | DailyCompletedActions | Partial | Needs a full result screen: score, rank, stats, streak, share |
| daily rewards | not found | **Missing** | Build the 7-day reward popup |
| my streak | StreakCalendarContent inside Daily | Partial | Make a separate Streak screen opened from the flame chip |
| missions | not found in UI (server data exists) | **Missing** | Build Missions screen |
| profile | ProfileModal inside Settings | Partial | Build a full Profile screen opened from the Home avatar |
| leaderboard | `LeaderboardScreen` | Exists | Check segmented tabs, filter chips, podium, pinned own row |
| shop | `ShopScreen` | Exists | Check layout; Arrow Pass section as in reference |
| arrow pass | ArrowPassTeaserCard | Partial | Full paywall screen, behind the `arrowPassEnabled` flag |
| themes | Shop ThemesContent tab | Partial | Acceptable as a tab only if it matches the reference grid |
| challenge level | not found | **Missing** | Build challenge intro popup for every 10th level |
| save your progress | not found | **Missing** | Build sign-in popup |
| settings | `SettingsScreen` | Exists | Check rows and toggles |
| logo and app icon | launcher assets | Exists | Verify the adaptive icon |

---

## 7. UI Fix List for Agents

Take tasks in order. Each task has acceptance criteria (AC). Do not mark a task done without a screenshot attached.

| ID | Task | AC |
| --- | --- | --- |
| UI-01 | `PaperBackground` (Section 3) and apply to all full screens | Dots visible on every full screen; no frame drops; popups have no dots |
| UI-02 | New bottom nav (Section 1) | Matches the spec in 1.1 on a 1080 x 2400 emulator; no pill; four tabs; hidden on non-top-level screens |
| UI-03 | Illustrated icon set (Section 2) and replace all Material icons | Zero `Icons.Rounded` imports in nav, HUD and reward areas; preview sheet committed |
| UI-04 | Align `CandyButton`, `GameCard`, banners, chips, empty states (Section 4) | Side-by-side with the offline reference shows the same shapes and colors |
| UI-05 | Daily screen: offline banner, pending chip, offline empty state, retry | Screen with network off looks like `daily challenge offline.png` |
| UI-06 | Home rebuild, with avatar button and no embedded level map | Matches the home reference layout (not its bezel) |
| UI-07 | Separate Levels screen | Reachable from Home; shows stars, current node, boss nodes, chests |
| UI-08 | Daily result screen | Shows score, rank, stats, streak, share, leaderboard link |
| UI-09 | Streak screen from the flame chip | Calendar, shields, milestones |
| UI-10 | Missions screen with claim flow | Three missions, bonus chest, reset timer; uses existing server data |
| UI-11 | Profile screen | Avatar, stats grid, achievements, sign-in row |
| UI-12 | Daily rewards popup | 7 tiles, claim and double-by-ad buttons |
| UI-13 | Challenge level intro popup | Every 10th level; crown, preview, rewards |
| UI-14 | Save progress sign-in popup | Google button and Not now; no forced login |
| UI-15 | Arrow Pass paywall | Behind the feature flag; plans, trial, clear cancel text, restore |
| UI-16 | Screenshot tests (Roborazzi) for every screen in light, Midnight and 130% font | CI fails on unreviewed diffs |
| UI-17 | Review sheet | A single image per screen: reference left, app screenshot right; owner signs off before release |

### 7.1 Review process

For each screen record a screenshot from a debug build, place it next to the reference, and check: layout order, spacing, palette, component shapes, icons, nav bar (standard only), and paper background. Allowed differences: text content, board arrangements, avatar images. Everything else must match or be written down as a deliberate difference in `docs/decisions.md`.

---

## 8. Definition of Done for the UI

- [ ] Standard nav bar on four top-level screens only
- [ ] Paper background on all full screens
- [ ] Custom illustrated icons replace stock icons in nav, HUD and rewards
- [ ] Offline Daily screen matches the owner's favorite reference
- [ ] All Missing and Partial rows in Section 6 resolved or documented
- [ ] Screenshot tests exist for every screen and pass in CI
- [ ] Owner approves the side-by-side review sheet
