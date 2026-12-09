# CheckMate design system: "Guest check"

How the CheckMate interface was reviewed and redesigned, and why each decision was made.
The redesign follows two references: an Apple Human Interface Guidelines review method and
Apple's *Designing Fluid Interfaces* motion principles, both translated for Android/Compose.

> CheckMate is an Android app. Apple's **platform conventions** (iOS tab bars, sheets, the
> macOS menu bar) don't apply to it. Its **principles and foundations** do: accessibility, colour,
> typography, layout, writing and motion. Native Android patterns (Material components,
> sentence-case labels, the system Back gesture) stay as they are.

---

## 1. Review of the previous design

**Thesis of the app:** split a restaurant bill fairly and get paid back.
**What it was remembered by:** nothing. It was a competent default Material theme in teal.

| # | Finding | Lens | Severity | Fix |
|---|---|---|---|---|
| 1 | Remove button on mate chips was an **18 dp** target (Android minimum 48 dp, Apple 44 pt) and sat right next to the label, so it was easy to hit by accident | Accessibility | **Critical** | The whole 48 dp chip is the target; it opens a menu with "Remove *name*" |
| 2 | The "Paid" switch and its text label were separate. The switch had no spoken name and its target was the bare switch | Accessibility | High | Switch + label form one `toggleable` control with role Switch and a label ("Ana paid") |
| 3 | No point of view: default Material palette, generic cards, money set like body text | Craft | High | Guest-check palette, torn-paper slips, monospaced money (sections 2–4) |
| 4 | Colour meanings overlapped: amber was used for both warnings and "owed", and teal for brand, links and paid | Visual | Medium | One colour, one meaning: green = act/settled, amber = owed, red = error |
| 5 | Amounts did not line up and receipts did not look like receipts | Craft | Medium | Dotted leader rows with tabular figures; every amount ends on one right edge |
| 6 | Screen changes used the default cross-fade, with no sense of direction | Motion | Medium | Forward slides in from the end edge, Back returns along the same path (spring) |
| 7 | No press feedback beyond the ripple; no reduced-motion handling | Motion / A11y | Medium | 97 % press dip on finger-down; every animation drops to a fade when animations are off |
| 8 | Search field always visible, even with one receipt | Simplicity | Low | Search appears from 4 receipts on |
| 9 | Main button said "Request via Revolut" without the amount | Writing | Low | "Request 53.35 RON": the label says exactly what happens |
| 10 | Mixed capitalisation ("Scan Anyway") | Writing | Low | Sentence case everywhere (the Android convention) |

---

## 2. Concept and signature

The idea comes from the restaurant **guest-check pad**: pale green paper, green ruled ink,
a bill torn off along a perforation. Once everyone has paid, the check is settled.

- **Signature element: the slip.** Every card that is "part of the bill" is a `GuestCheck`:
  paper on a darker desk, a monospaced eyebrow (`GUEST CHECK`, `CHECK FOR ANA`), a dotted
  perforation under it and a **saw-tooth torn bottom edge** (`GuestCheckShape`).
- **One defining moment: the settled seal** (UI-1, replaced the rotated PAID stamp, which
  overlapped content and read as decoration). When the last mate is marked paid, a 56 dp
  green circle appears on the receipt's status slip and its white check mark **draws itself**
  (path trim 0 → 1 over 350 ms), settling with a small overshoot and a confirm haptic. The
  slip then reads "All settled · Paid back on 12 Nov".
- **Quiet status everywhere else:** on Home a status pill sits in the slip's header row
  ("✓ Settled" in green, or a neutral "1 of 3 paid"), and paid mates get a small green check
  badge on their avatar, a struck-through amount and "Paid 12 Nov".
- **Restraint:** everything else stays quiet. Section titles are muted sans text, and controls
  are standard Material components. All the boldness goes into the slips.

Why it isn't a template: it is not warm cream, a serif and terracotta; not near-black with one
neon accent; not a hairline-rule broadsheet. The palette and the shapes come from the product's
own world, a restaurant bill.

---

## 3. Colour tokens

Contrast ratios are WCAG 2.x, measured against `paper` (the surface text sits on).
Text needs at least 4.5:1; non-text UI such as input borders needs at least 3:1.

| Token | Role | Light | Contrast | Dark | Contrast |
|---|---|---|---|---|---|
| `paper` | Slips, sheets, bars | `#F7FAF5` | (surface) | `#18211C` | (surface) |
| `desk` | Screen background | `#E9F0E7` | | `#0E1512` | |
| `ink` | Primary text | `#17211C` | **15.7:1** | `#E4EDE7` | **13.8:1** |
| `inkMuted` | Secondary text | `#4A5A51` | **6.9:1** | `#A6B8AD` | **7.9:1** |
| `checkGreen` | Primary actions, settled seal and pill | `#1D6B48` | **6.1:1** | `#7BD6A6` | **9.4:1** |
| on `checkGreen` | Button text | `#FFFFFF` | **6.5:1** | `#00391F` | **7.5:1** |
| `owed` | Money still owed to you | `#8F5300` | **5.9:1** | `#F2B45E` | **9.0:1** |
| `outline` | Input borders (non-text) | `#6B8274` | **3.9:1** | `#7F978A` | **5.3:1** |
| `rule` | Dotted leaders (decorative only) | `#B9CDB8` | 1.6:1 | `#34443B` | – |
| `error` | Errors, destructive | `#B3261E` | 6.2:1 | `#FFB4AB` | – |

**One colour, one meaning.** Green means "act" or "settled". Amber appears only on money
still owed. Red is only for errors and Delete. Status is always backed by text ("Not paid",
"2 of 3 paid"), so it never depends on colour alone.

Avatar colours are muted to match: `#1D6B48 #8F5300 #34558A #7D3C62 #5A4A8A #2C6A70 #74492A #4A5A51`,
and white initials on each measure 6.2–7.8:1.

Defined in [`ui/theme/Color.kt`](../app/src/main/java/com/checkmate/ui/theme/Color.kt) and mapped to
Material roles in [`Theme.kt`](../app/src/main/java/com/checkmate/ui/theme/Theme.kt). Brand-only roles are
read through `CheckMateTheme.colors`.

---

## 4. Typography

- **System sans (Roboto)** for navigation, controls and text: it is legible, familiar and scales
  with the user's font size.
- **System monospace with tabular figures** for money and receipt lines (`MoneyType`), so columns
  line up like a printed check. This is where the brand lives.
- **Size-specific tracking:** large text is tightened (−0.02 em at 32–36 sp), small labels are opened
  up (+0.04 em at 11 sp), and body text stays at 0. Leading is tight on headings and comfortable on body.

| Style | Size / leading | Weight | Tracking |
|---|---|---|---|
| headlineLarge | 32 / 36 sp | SemiBold | −0.02 em |
| titleLarge | 22 / 28 sp | SemiBold | −0.005 em |
| titleMedium | 17 / 22 sp | SemiBold | 0 |
| bodyLarge | 17 / 24 sp | Regular | 0 |
| bodyMedium | 15 / 21 sp | Regular | 0 |
| labelSmall | 11 / 14 sp | Medium | +0.04 em |
| `MoneyType.hero` | 34 / 38 sp mono | Bold | −0.03 em |
| `MoneyType.large` | 22 / 28 sp mono | Bold | −0.02 em |
| `MoneyType.line` | 14 / 20 sp mono | Regular | 0 |
| `MoneyType.eyebrow` | 11 / 14 sp mono | Bold | +0.14 em |

Sizes are in `sp`, so all text follows the system font-size setting.

---

## 5. Motion

Apple describes a spring by **damping ratio** (1.0 = no overshoot) and **response** (seconds).
Compose takes damping ratio and stiffness; for a unit mass, `stiffness = (2π / response)²`.

| Token | Damping | Response | Used for |
|---|---|---|---|
| `Motion.standard()` | 1.0 | 0.35 s | Screen transitions, progress bar, photo expand |
| `Motion.press()` | 1.0 | 0.15 s | Press feedback (scale to 97 %) |
| `Motion.impact()` | 0.7 | 0.30 s | The settled seal landing (the only overshoot in the app) |

- **Feedback on touch-down, not release** (`Modifier.pressable`): cards and slips respond the
  moment a finger lands.
- **Springs, not fixed durations,** so a transition interrupted by a quick Back reverses
  from wherever it is, with no jump.
- **Spatial consistency:** a screen enters from the end edge and Back sends it out the same way.
- **Reduced motion:** when *Remove animations* is on (animator scale 0), slides become 150 ms
  cross-fades, the press dip is skipped and the seal simply appears, already drawn. Motion is never the only
  carrier of meaning.

Defined in [`ui/theme/Motion.kt`](../app/src/main/java/com/checkmate/ui/theme/Motion.kt).

---

## 6. Accessibility checklist

- [x] Text contrast ≥ 4.5:1 in light and dark (lowest is 5.9:1); input borders ≥ 3:1
- [x] Touch targets ≥ 48 dp (chips, paid toggle, icon buttons)
- [x] Status never by colour alone ("Not paid", "2 of 3 paid", the settled seal is announced as "All settled")
- [x] Every icon-only button has a description ("Copy request for Ana", "Delete check")
- [x] Receipt lines read as one phrase ("Pizza Margherita, 42.50 RON") instead of three fragments
- [x] Text scales with the system font size (`sp` throughout)
- [x] Reduced-motion fallback for every animation
- [x] Light and dark appearance, following the system setting (no in-app switch)

Verified by `RedesignComponentsTest` (on device) and the contrast measurements above.

---

## 7. Not done (deliberately or yet)

- **Translucent, blurred bars:** Compose has no built-in backdrop blur and a library was not worth
  adding for a lab app. Bars are solid paper with a soft shadow.
- **Custom display font:** the system monospace is used for money. A bundled font such as
  IBM Plex Mono would be more refined but adds a dependency and licence file.
- **Haptics** on each "Paid" toggle (the settled moment already has a confirm haptic).
