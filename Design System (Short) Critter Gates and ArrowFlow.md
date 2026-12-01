# Design System (Short): Critter Gates and ArrowFlow

*Version 1.0 | 1 Dec 2026 | For AI coding agents and designers | Companion to the Master Build Spec*

**Priority order when sources disagree:** (1) the Master Build Spec text, (2) this design system, (3) the reference images. The images are AI-generated mood and layout references. They can contain garbled text, inconsistent icons, wrong arrow geometry, and overlapping shapes. Never copy a board layout from an image; boards are always drawn by the game engine on a strict grid.

---

## 1. Handoff of reference images

- Export every screen from the ElevenLabs flows into `docs/design/screens/`: Critter Gates flow `Bdd6d8SH4Ku2OLWt7CyJ` (17 screens) and ArrowFlow flow `0IQEiriIJEKhJ4cF0kMR` (26 screens).
- Name files `NN-screen-name.png` (for example `01-gameplay.png`), one folder per game: `docs/design/screens/critter-gates/` and `docs/design/screens/arrowflow/`.
- Add `docs/design/screens/README.md` with this rule: **images show mood, palette, spacing and layout only; text, icons and board geometry in them are not authoritative.**
- Known flaw, ArrowFlow `01-gameplay.png`: several arrows overlap, a few have two arrowheads or curled ends, and the board looks looser than the real grid. Keep it in the folder as the style source (the other screens were generated from it) and rename it `01-gameplay-STYLE-ONLY.png`.
- Known flaw, Critter Gates: gates show counters like 1 left; the final gates show a queue strip of colored dots.

---

## 2. Shared foundations (both games)

### 2.1 Spacing and layout

- Base unit 4 dp. Scale: 4, 8, 12, 16, 24, 32, 48, 64.
- Screen side margin 16 dp; card inner padding 16 dp; gap between cards 12 dp; section gap 24 dp.
- Minimum touch target 48 x 48 dp. Primary button height 56 dp, secondary 48 dp, chip 36 dp, list row 64 dp, bottom tab bar 64 dp.
- Popups: max width 360 dp, centered; background scrim is the ink color at 55% opacity.
- Support 360 to 480 dp phone widths first; tablets and foldables center content at max width 600 dp.

### 2.2 Shape and elevation

| Token | Value |
| --- | --- |
| radius-sm | 8 dp (chips, small tags) |
| radius-md | 16 dp (cards, rows) |
| radius-lg | 24 dp (large cards, banners) |
| radius-popup | 28 dp |
| radius-pill | 999 dp (buttons, progress bars) |
| elevation-1 | y 2 dp, blur 8 dp, ink at 12% |
| elevation-2 | y 6 dp, blur 16 dp, ink at 16% |
| elevation-3 | y 12 dp, blur 28 dp, ink at 20% (popups) |

Style is flat 2D with soft shadows and a thin darker outline (about 20% darker than the fill) on game pieces. No 3D, no heavy gradients.

### 2.3 Typography

Display and buttons: **Baloo 2** (covers Devanagari). Body: **Nunito** (or system font). Hindi fallback: **Noto Sans Devanagari**. **VERIFY** the license of each (open licenses such as OFL) and bundle only the weights used.

| Style | Size / line | Weight |
| --- | --- | --- |
| Display | 32 / 40 | Bold |
| Title | 24 / 32 | Bold |
| Heading | 20 / 28 | SemiBold |
| Body | 16 / 24 | Regular |
| Caption | 13 / 18 | Medium |
| Button | 18 / 24 | SemiBold |
| Numbers (score, coins, timers) | tabular figures | SemiBold |

All sizes use `sp` and must survive 130% font scaling without clipping.

### 2.4 Motion

| Token | Duration | Easing |
| --- | --- | --- |
| micro (press, toggle) | 100 ms | standard |
| standard (fades, slides) | 200 ms | standard `(0.2, 0, 0, 1)` |
| popup in / out | 240 ms / 180 ms | emphasized with 4% overshoot |
| emphasis (win, reward) | 320 to 600 ms | emphasized |

Rules: pressed controls scale to 0.97; reward numbers count up in 500 ms; confetti lasts under 1.5 s; with Reduced motion on, replace shakes and overshoots with simple fades and cut durations in half. Stop all animation when the app is backgrounded.

### 2.5 Iconography

Rounded stroke icons on a 24 dp grid, 2 dp stroke, rounded caps. Use Material Symbols Rounded for generic icons (settings, back, close, share, calendar, trophy; **VERIFY** license) and draw custom vector icons for: heart, coin, flame, hint bulb, undo, shield, crown, star, chest, play-for-reward. Icons never carry meaning by color alone.

### 2.6 Components

| Component | Spec |
| --- | --- |
| **Primary button** | Pill, 56 dp, green or teal fill (game accent), white label; pressed = 8% darker + scale 0.97; disabled = 40% opacity; loading = spinner replaces label |
| **Reward-ad button** | Pill, amber fill, ink label, play icon at left; always paired with what the player gets (for example +1 heart) |
| **Secondary button** | Pill, 48 dp, 2 dp accent outline, accent label |
| **Text button** | Caption or body size, accent color, 48 dp hit area |
| **Card** | radius-md, surface color, elevation-1, 16 dp padding |
| **Popup** | radius-popup, surface color, elevation-3, optional ribbon title, close X (48 dp hit area) top right, max one primary action |
| **Top bar** | 56 dp; hearts at left, title centered, action icon at right; coins and streak chips on Home |
| **Bottom tab bar** | 64 dp, 4 tabs, icon + label, selected tab has a pill indicator in the accent color |
| **Chip** | radius-pill, 36 dp, filled when selected |
| **Progress bar** | 12 dp high, pill, track at 15% ink, fill in accent |
| **List row** | 64 dp, avatar or icon left, text, value right; own row highlighted in the accent tint |
| **Toggle** | 52 x 32 dp, accent when on |
| **Banner** | amber tint, 48 dp, icon + one line; used for offline and pending-sync states |
| **Toast** | pill, ink fill, white text, 2.5 s, bottom above the tab bar |

### 2.7 Common game UI elements

- **Heart:** red `#FF5A5F`, 24 dp in the top bar; empty hearts are an outline in 30% ink. Lost heart pops and fades in 300 ms.
- **Coin:** gold disc with a simple inner mark; counters use tabular numbers.
- **Flame (streak):** orange flame with the day count; grey when at risk.
- **Star:** gold filled for earned, outline for missed; 3 stars max.
- **Reward chip:** shows the icon and amount; a tap on a reward-ad button always shows what will be granted.

### 2.8 States and feedback

Every screen needs a loading state (skeleton or spinner after 400 ms), an empty state (a tidy illustration plus one line plus one action), and an error or offline state (amber banner, retry). Bump feedback: shake 160 ms, a reason icon for 600 ms, a light haptic. Success: pop scale 1.08 and a soft chime.

### 2.9 Accessibility

Text contrast at least 4.5:1 (large text 3:1); piece colors always have a second cue (pattern or shape); every interactive element has a content description; focus order follows visual order; Reduced motion, haptics and sound toggles in Settings; Colorblind mode increases pattern size.

### 2.10 Implementation notes (Kotlin and Compose)

- Put tokens in `core/designsystem` as a `GameTokens` object (spacing, radius, elevation, motion) and map colors to a Material 3 `ColorScheme` with light and dark variants.
- One composable per component above (`GameButton`, `RewardButton`, `GameCard`, `GamePopup`, `GameTopBar`, `GameTabBar`, `GameChip`, `GameProgress`, `GameRow`, `GameBanner`); no screen styles a raw `Button`.
- Pieces (critters, arrows, gates) are drawn on a Canvas from parameters, never from bitmaps.
- Add screenshot tests for each component in light, dark, and 130% font scale.

---

## 3. Critter Gates theme

**Mood:** cozy, soft, friendly. Cream background, pastel pieces, rounded everything.

| Role | Hex (approximate; confirm with a color picker on the reference images) |
| --- | --- |
| Background | `#FFF6E5` |
| Surface | `#FFFFFF` |
| Ink | `#2B2D42` |
| Primary (buttons) | `#3DCB7B` |
| Reward amber | `#FFC247` |
| Heart / danger | `#FF5A5F` |
| Critter colors (in order) | coral `#FF7A6B`, mint `#5ED6A6`, sky `#5BB8F5`, sunny `#FFD35C`, lavender `#A98BFF`, pink `#FF8FC8`, orange `#FFA24D`, teal `#3CC8C8` |

Each critter color also has a belly pattern: none, stripe, dot, zigzag, ring, plus, check, wave.

**Piece specs:** critter body is a rounded capsule or blob (corner radius about 40% of the cell) with a darker bottom shade and two white eyes whose pupils look in the facing direction; long critters are chained segments with the face on the head cell; Sleepy critters have closed-eye arcs and a floating zzz. Gates are burrow arches on the perimeter with a rim in the next-queue color and a **queue strip** of dots (next dot larger and outlined); full gates dim and show a closed door. Squash and stretch up to 1.25x along the slide direction. Full critter, gate and parts-kit rules are in the Master Build Spec, Section 11.

**Dark theme:** background `#1E2033`, surface `#2A2D45`, ink `#F4F1EA`; critter colors unchanged but outlines lightened.

---

## 4. ArrowFlow theme

**Mood:** calm, focused, premium, minimal. Off-white dotted background, thick rounded arrows, quiet palette.

| Role | Hex (approximate; confirm with a color picker on the reference images) |
| --- | --- |
| Background | `#FBF7F2` with a faint dot grid at 8% ink |
| Board surface | `#FFFDFB` with a 2 dp border `#D9CBC2` |
| Surface | `#FFFFFF` |
| Ink | `#5B4A4A` (titles), `#2F2A2A` (body) |
| Primary (buttons) | teal `#4FA59C` |
| Reward amber | `#F8AE50` |
| Heart / danger | `#EF5350` |
| Arrow colors | deep blue `#3C6E9F`, teal `#62B0A8`, coral `#FF7E67`, amber `#F8AE50`, violet `#9A62B0`, slate `#6F7694` |

**Arrow rendering spec:** every arrow lies on whole grid cells and **never overlaps another arrow**. Stroke width about 0.46 of a cell, round joins and caps, one triangular head at the end only (width about 1.0 cell, length about 0.7 cell), outline about 20% darker than the fill, soft drop shadow (elevation-1). Slide animation 140 to 220 ms ease-out with three fading ghost frames as a trail. A blocked arrow flashes red for 160 ms with a small bump icon. Pair colors with a second cue for colorblind mode: dashed or dotted line style per color.

**Themes (cosmetic, shipped as data):** Classic Paper, Midnight, Sunset, Forest, Ocean, Mono. A theme only changes tokens: background, board surface, arrow palette, and accent; layout never changes.

**Dark theme (Midnight):** background `#14182B`, board `#1D2340`, ink `#EDEAF5`, arrows brightened by 12% with outlines kept.

---

## 5. Design acceptance checklist

- [ ] Tokens (spacing, radius, elevation, motion, colors) exist in `core/designsystem` and no screen hard-codes values
- [ ] All components in 2.6 implemented with default, pressed, disabled, and loading states
- [ ] Light and dark themes verified; Critter Gates and ArrowFlow switch by build flavor or config
- [ ] 130% font scale and 360 dp width cause no clipped text
- [ ] Contrast at least 4.5:1 for text; every piece color has a non-color cue
- [ ] Reduced motion honored; haptics and sound toggles work
- [ ] Every screen has loading, empty, and error or offline states
- [ ] Screens compared side by side with the reference images for mood, spacing and layout (not text or geometry)
- [ ] Colors confirmed with a color picker on the reference images and the hex values in this doc updated
