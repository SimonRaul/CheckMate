# CheckMate: review and specs

**Status:** draft for team review · **Date:** 8 Dec 2026 · **Base branch:** `feature/checkmate-redesign`

This document has two parts:

1. **Review** (§1): what works and what doesn't in the current app, covering UI, UX and functionality.
2. **Specs** (§3–§11): every task we plan to do, each with a **Done when** checklist.

**How to use it**

- Each task has an ID (`AUTH-2`, `UI-1`, …). Put it in branch names, commits and PR titles, e.g. `AUTH-2: register screen`.
- **Priority:**
  - **P0:** must have for the next demo.
  - **P1:** should have.
  - **P2:** nice to have.
- A task is done when **all** of its boxes are ticked **and** it meets the global Definition of Done (§2).

---

## 1. Review of the current app

**Rating:**
- **Visual design: good.** The "guest check" look has a point of view, contrast passes everywhere and touch targets meet the 48 dp minimum.
- **Product flow: needs work.** There are no accounts, the Revtag is effectively mandatory, friends are saved without asking, nothing can be undone, and saved checks can't be edited.

**The app's job:** split a restaurant bill fairly and get paid back.
**What people will remember:** one printed check per friend, with exact amounts.

### 1.1 Findings

| ID | Area | Finding | Severity | Task |
|---|---|---|---|---|
| R1 | Accounts | No login. Anyone holding the phone sees every check, and the payer is always "You" | High | AUTH-1…4 |
| R2 | Navigation | Top-right **gear** opens Settings. There's no notion of "me" (name, username, email) | Medium | PROF-1, PROF-2 |
| R3 | Settings | "Receipt scanning" shows the Gemini model name. That's developer information, not something a user can act on | Low | PROF-3 |
| R4 | Settings | Two Save buttons (top bar and bottom) do the same thing | Low | PROF-2 |
| R5 | Revtag | Revtag is effectively required: *Scan bill* opens a nag dialog every time and every *Request* button is disabled without it | High | PAY-1, PAY-2 |
| R6 | Friends | Every mate on a saved check becomes a saved friend automatically (`ReceiptRepository` lines 89–90). People get friends they never chose; there's no add or edit, and delete has no confirmation | High | FRND-1…3 |
| R7 | Paid status | The rotated **PAID** stamp overlaps the slip content, reads as decoration and looks unfinished | Medium | UI-1 |
| R8 | Paid status | `paid_at` is stored but never shown ("paid when?") | Low | UI-2 |
| R9 | Scan | No way to cancel while Gemini reads a bill, which can take up to about 90 s with the fallback | High | FIX-1 |
| R10 | Scan | The error dialog's **"Try again"** only closes the dialog; the user has to pick the photo again | Medium | FIX-2 |
| R11 | Scan | When camera permission is permanently denied, the app keeps asking and never offers a way to Settings | Low | FIX-8 |
| R12 | New check | Closing the flow (✕ or Back on Scan) silently throws away every item and mate entered | High | FIX-3 |
| R13 | New check | Tip presets differ: Settings offers 20%, Summary only 0–15%. A 20% default shows up as "Other" | Medium | FIX-5 |
| R14 | Review | Each item takes about ⅓ of the screen (two outlined fields plus a stepper); a 10-line bill is a long scroll | Medium | UI-3 |
| R15 | Review | Weighed items such as `0.352 BUC × 190.00 = 66.88` show as "1× … 66.88"; only whole quantities are supported | Medium | FIX-6 |
| R16 | Review | A *suggested* tip printed on the bill ("Sugestie bacsis 17.00 lei") may be taken as a tip that was paid | Medium | FIX-7 |
| R17 | Review | Merchant names arrive as printed ("TRATTORIA ROMA SRL") | Low | UI-5 |
| R18 | Assign | With 4+ mates the chips wrap onto 2–3 lines per item; "Uneven split?" is always visible; there's no faster "assign by person" | Medium | UI-4 |
| R19 | Saved checks | A saved check can't be edited, only marked paid or deleted | High | FEAT-1 |
| R20 | Forgiveness | Deleting a check or removing a mate can't be undone | Medium | FIX-4 |
| R21 | Language | All text is hard-coded English in Kotlin (`strings.xml` holds 1 string), and money shows as `53.35 RON`. The users are Romanian students | Medium | L10N-1 |
| R22 | Dev | Running device tests uninstalls the app and wipes its data | Low | QA-2 |
| R23 | QA | Dark mode of the new palette hasn't been checked on a device | Medium | QA-1 |
| R24 | Scan | After a scan, Review has only a back arrow. There is no explicit **Cancel**, so the user can't tell how to abandon the check or whether the arrow discards it | Medium | FIX-10 |
| R25 | Revtag | The Revtag field shows an example link under it. It adds noise, and the field is optional now | Low | PROF-4 |
| R26 | Accounts | With local accounts there is no way to delete an account and its data from the phone | Low | AUTH-5 |

### 1.2 What works (keep it)

- **Printed check per mate** on Summary: each line shows the mate's exact share (`⅓ Limonada …… 6.00`), and amounts line up on one right edge.
- **Exact splitting:** leftover bani are handed out so totals always match the bill (42.50 split 3 ways = 14.17 / 14.17 / 14.16).
- **One colour, one meaning:** green = act or settled, amber = still owed, red = error. Every text colour is at least 5.9:1 contrast in light and dark.
- **Draft until Save:** nothing is written to the database until the user taps Save.
- **Gemini fallback model** and clear error messages. Manual entry always works.
- **Instant press feedback**, symmetric transitions, and a reduced-motion fallback.

---

## 2. Global Definition of Done

Every task must meet all of these, on top of its own checklist.

- [ ] `./gradlew assembleDebug assembleRelease` succeeds with no new warnings.
- [ ] All unit tests (`testDebugUnitTest`) and device tests (`connectedDebugAndroidTest`) pass.
- [ ] New logic has unit tests. Each new screen has at least one Compose UI test for its main path.
- [ ] No secrets committed: `.env` stays git-ignored and no API key appears in code or tests.
- [ ] Checked on the emulator in **light and dark**; screenshots attached to the PR.
- [ ] Touch targets ≥ 48 dp, colours only from theme tokens (no hard-coded hex in screens), every icon-only button has a `contentDescription`, and the layout still works at 200% font size.
- [ ] Copy is sentence case, and error messages say what went wrong and how to fix it.
- [ ] Any Room schema change bumps the DB version, adds a `Migration`, has a `MigrationTestHelper` test and commits the exported schema JSON.
- [ ] Docs updated where relevant: README screen table, `docs/DESIGN.md` for visual changes, `PLAN.md` for schema changes.
- [ ] PR reviewed and approved by one teammate.

---

## 3. Epic A: Accounts (login and register), P0

**Decision: local accounts, stored in Room on the device.** This keeps the lab's local-persistence requirement and needs no server.

What it means:
- An account exists only on the phone where it was created.
- There is no password reset by email and no sync between devices. Both are out of scope (§13); Firebase Auth would be the upgrade path.
- Passwords are never stored in plain text.

### Data model changes (DB version 1 → 2)

```
users            id PK · first_name · last_name · username (UNIQUE, NOCASE)
                 email (UNIQUE, NOCASE) · password_hash · password_salt
                 revtag (NULL) · created_at
receipts         + user_id FK → users ON DELETE CASCADE (indexed)
contacts         + user_id FK → users ON DELETE CASCADE; UNIQUE (user_id, name COLLATE NOCASE)
user_settings    keyed by user_id (PK, FK → users) instead of the singleton id = 1;
                 revtag moves to users.revtag
```

### AUTH-1 · Data layer: users, password hashing, session (P0)

Add a `users` table, hash passwords safely, remember who is signed in, and make every query belong to that user.

**Done when:**
- [ ] The `users` table and the FK changes above exist, behind `Migration(1, 2)`.
- [ ] The migration keeps existing data: the first account registered on the device "claims" existing checks, friends and settings. Covered by a `MigrationTestHelper` test.
- [ ] `PasswordHasher` uses PBKDF2WithHmacSHA256 with a 16-byte random salt per user, ≥ 120 000 iterations and a 256-bit key, and compares in constant time.
- [ ] Unit tests: the same password with two salts gives two different hashes; `verify` returns true for the right password and false for a wrong one.
- [ ] `SessionRepository` stores the signed-in user id (DataStore Preferences) and exposes `currentUser: Flow<User?>`.
- [ ] Every query (history, owed total, friends, settings) is scoped to the signed-in user. Test: user B sees none of user A's checks or friends.

### AUTH-2 · Register screen (P0)

Fields, in this order: **First name, Last name, Username, Email, Password, Revtag (optional).**

```
┌──────────────────────────────┐
│ ←  Create account            │
│                              │
│ First name   [ Bianca      ] │
│ Last name    [ Sava        ] │
│ Username     [ bianca.s    ] │
│ Email        [ b@uni.ro    ] │
│ Password     [ ••••••••  👁 ] │
│   At least 8 characters,     │
│   with a letter and a number │
│ Revtag (optional)            │
│              [@ bianca     ] │
│   Lets mates pay you with    │
│   one tap on Revolut         │
│                              │
│ [      Create account      ] │
│ Already have an account?     │
│ Sign in                      │
└──────────────────────────────┘
```

| Field | Rules | Error message |
|---|---|---|
| First name, Last name | Required, 1–40 characters: letters including ă â î ș ț, spaces, `-`, `'` | "Enter your first name" / "Enter your last name" |
| Username | Required, 3–20 characters `a-z 0-9 . _`, unique (case-insensitive) | "3–20 letters, numbers, . or _" / "That username is taken" |
| Email | Required, valid format (`Patterns.EMAIL_ADDRESS`), unique | "Enter a valid email" / "An account with this email already exists" |
| Password | ≥ 8 characters with at least one letter and one digit; show/hide toggle | "At least 8 characters, with a letter and a number" |
| Revtag | **Optional.** If filled in, same rules as today (`RevolutLinkBuilder.revtagError`); the `@` prefix is shown in the field | the existing revtag messages |

**Done when:**
- [ ] Errors appear when a field loses focus, not while the user is still typing.
- [ ] **Create account** is enabled only when every required field is valid.
- [ ] Keyboards fit each field (email keyboard for email, password field for password); the IME action is *Next* on every field and *Done* on the last.
- [ ] Autofill hints are set (new username, email address, new password) so a password manager can save the credentials.
- [ ] On success, the account is created, the user is signed in and Home opens. The register screen is not left in the back stack.
- [ ] The Revtag from registration pre-fills Profile and is used for payment links (Epic C).
- [ ] UI test: a valid form creates an account; a duplicate username shows "That username is taken".

### AUTH-3 · Login screen (P0)

```
┌──────────────────────────────┐
│        CheckMate             │
│                              │
│ Username or email [        ] │
│ Password          [     👁 ] │
│                              │
│ [         Sign in          ] │
│ New here? Create an account  │
└──────────────────────────────┘
```

**Done when:**
- [ ] The user can sign in with **username or email** plus password.
- [ ] A wrong credential shows one generic message: "Username/email or password is incorrect". It never reveals which part was wrong.
- [ ] After 5 failed attempts in a row, **Sign in** is disabled for 30 s with a visible countdown.
- [ ] The user stays signed in across app restarts until they sign out.
- [ ] Autofill hints (username, password) are set.
- [ ] UI test: correct credentials open Home; a wrong password shows the error.

### AUTH-4 · App start and navigation gate (P0)

**Done when:**
- [ ] On launch the app reads the session. Signed out → Login; signed in → Home. Home never flashes before the redirect (use the SplashScreen API while deciding).
- [ ] Login and Register live in their own nav graph. After signing in, the auth graph is removed from the back stack, so Back on Home exits the app.
- [ ] **Sign out** (in Profile) clears the session, shows Login and clears the back stack.

### AUTH-5 · Delete account (P2)

**Done when:**
- [ ] Profile has **Delete account** below **Sign out**, in the error colour.
- [ ] It asks for the current password and confirmation: "Delete your account? Your checks and friends on this phone will be deleted. This can't be undone."
- [ ] Deleting removes the user row; the `ON DELETE CASCADE` FKs remove their checks, friends and settings. Saved bill photos of that user are deleted from storage.
- [ ] The session is cleared and the app shows Login with an empty back stack.
- [ ] Tests: after deletion no rows of that user remain in any table, and another user's data is untouched.

---

## 4. Epic B: Profile replaces Settings, P0

### PROF-1 · Profile icon instead of Settings (P0)

**Done when:**
- [ ] The top-right **gear** on Home is replaced by the user's **avatar**: 32 dp, initials from first and last name, colour from the avatar palette.
- [ ] It opens the Profile screen. Its `contentDescription` is "Profile".
- [ ] The icon-only button keeps a 48 dp touch target.

### PROF-2 · Profile screen (P0)

```
┌──────────────────────────────┐
│ ←  Profile                   │
│      (BS)  Bianca Sava       │
│            @bianca.s         │
│            b@uni.ro          │
│            [Edit profile]    │
│ Payments                     │
│   Revtag (optional) @bianca  │
│   Currency            RON ▾  │
│ Splitting                    │
│   Default tip  0 5 10 15 20% │
│ Payment message      Edit  › │
│ Friends (4)                › │
│ Change password            › │
│ Sign out                     │
└──────────────────────────────┘
```

**Done when:**
- [ ] The header shows avatar, full name, @username and email.
- [ ] **Edit profile** changes first and last name, username, email and Revtag, with the same validation as Register (AUTH-2).
- [ ] **Change password** asks for the current password and a new one, with the same rules as Register.
- [ ] The existing settings (currency, default tip, message template with preview) move here unchanged.
- [ ] The separate "Your name (optional)" field is removed; the first name from the account is used instead.
- [ ] The group message is signed with the user's first name. "You" stays on in-app screens.
- [ ] Each editable section has **one** Save action; there are no duplicate Save buttons.
- [ ] **Sign out** asks for confirmation ("Sign out of CheckMate?") and then behaves as in AUTH-4.
- [ ] The old Settings route and screen are deleted.

### PROF-3 · Remove "Receipt scanning" from settings (P0)

**Done when:**
- [ ] The Gemini status section (model and fallback names) no longer appears in any user-facing screen.
- [ ] The missing-key message still appears where it matters: on the Scan screen (already implemented).

### PROF-4 · Remove the example link under Revtag (P0)

**Done when:**
- [ ] The example or preview link (e.g. `revolut.me/…`) under the Revtag field is removed in **Profile** and **Register**.
- [ ] Only the short helper text stays: "Lets mates pay you with one tap on Revolut".
- [ ] Revtag validation is unchanged, and `RevolutLinkBuilder` still builds the real link used in payment messages.
- [ ] No string resource or test refers to the removed example link. A UI test checks it isn't shown.
- [ ] The "Your name (optional)" field is gone from Profile too (see PROF-2).

---

## 5. Epic C: Revtag is optional, P0

### PAY-1 · No more Revtag nag (P0)

**Done when:**
- [ ] **Scan bill** always starts scanning directly. The "Add your Revtag first?" dialog is deleted from Home.

### PAY-2 · Payment requests without a Revtag (P0)

**Done when:**
- [ ] **Request** and **Request all** are enabled whenever the amount is > 0, with or without a Revtag.
- [ ] With a Revtag, the message includes the Revolut link, as today.
- [ ] Without a Revtag, the message has no link and no dangling words. The template line that holds `{link}` is dropped cleanly. For example:
  `Hey Ana! 🧾 Your share from Trattoria (11 Nov 2026) is 53.35 RON (Pizza, ½ Limonada). — sent with CheckMate`
- [ ] Summary shows a one-time, dismissible tip: "Add your Revtag in Profile to include a one-tap Revolut link."
- [ ] Unit tests in `PaymentMessageBuilderTest` cover the message with and without a Revtag, using the default template and a custom one.

### PAY-3 · Revtag can be cleared (P0)

**Done when:**
- [ ] An empty Revtag is valid in Register and Profile. Validation runs only when the field is not empty.
- [ ] Clearing it in Profile removes links from future messages; already-sent messages are unaffected.

---

## 6. Epic D: Friends are saved on purpose, P0

### FRND-1 · Stop auto-saving friends (P0)

**Done when:**
- [ ] `ReceiptRepository.saveReceipt` no longer calls `contacts.findOrCreate`. A mate is linked to a contact only if they were picked from saved friends or saved explicitly (FRND-2).
- [ ] Test: saving a check with a new mate "Bob" creates **no** contact row.

### FRND-2 · "Save as friend" button (P0)

**Done when:**
- [ ] The **Add mate** dialog has a **Save to friends** checkbox, off by default.
- [ ] The mate chip menu on Assign has **Save as friend** (bookmark icon). If the mate is already a friend, it shows **Saved as friend** and is disabled.
- [ ] On Receipt detail, each mate row's overflow menu (⋮) has **Save as friend**.
- [ ] Saving shows a snackbar "Ana saved to friends" with **Undo**.
- [ ] A name that matches an existing friend (case-insensitive) links to that friend instead of creating a duplicate.

### FRND-3 · Friends screen (P1)

**Done when:**
- [ ] Profile → **Friends** lists saved friends: avatar, name, number of checks shared.
- [ ] The user can **add** a friend (name, optional phone), **rename** one and **delete** one.
- [ ] Delete asks for confirmation: "Delete Ana? Old checks keep the name."
- [ ] The empty state explains how friends get saved.

### FRND-4 · Friend balances (P2)

**Done when:**
- [ ] Each friend shows the total they still owe across all checks.
- [ ] Tapping a friend lists their checks.

---

## 7. Epic E: UI polish

### UI-1 · New "paid" indicator, replacing the PAID stamp (P0)

The rotated stamp goes. Paid status becomes a clear, non-overlapping element, plus one small celebratory moment when a check is fully settled.

```
Home slip (header row)            Receipt detail (status slip)
┌───────────────────────────┐     ┌───────────────────────────┐
│ Trattoria Roma  ✓ Settled │     │  ( ✓ )  All settled       │
│ 11 Nov 2026 · 2 mates     │     │         Paid back 12 Nov  │
│ 123.75 RON                │     │  123.75 RON               │
└╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲┘     └╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲╱╲┘
Not settled: neutral pill "1 of 3 paid" + amber "48.40 still owed"
Mate row when paid: (A✓) Ana  ~~53.35 RON~~  Paid 12 Nov
```

**Done when:**
- [ ] `PaidStamp` is removed from Home and Receipt detail.
- [ ] **Home slip:**
  - When settled, a **status pill** sits in the header row and never overlaps text: green container, check icon, label "Settled".
  - Otherwise, a neutral pill "1 of 3 paid" and the amber amount still owed.
- [ ] **Receipt detail, when the last mate is marked paid:**
  - A **settled seal** appears: a 56 dp circle in `checkGreen` with a white check mark that **draws itself** (path trim 0 → 1 over about 350 ms, then a `Motion.impact()` scale settle).
  - The title becomes **"All settled"**, with the subtitle "Paid back on <date>".
  - A confirm haptic plays at that moment.
- [ ] With reduced motion, the seal appears without animation.
- [ ] **Mate rows:** paid mates get a small green check badge on the avatar, a struck-through amount and the date they paid (UI-2).
- [ ] The settled indicator has the content description "All settled". The existing UI test is updated: indicator present only when everyone has paid.
- [ ] `docs/DESIGN.md` §2 is updated to describe the new indicator.

### UI-2 · Show when someone paid (P1)

**Done when:**
- [ ] Detail mate rows show "Paid 12 Nov" from `paid_at`.

### UI-3 · Compact item editing on Review (P1)

**Done when:**
- [ ] Each item is a single row: `Pizza Margherita · 1 × 42.50 = 42.50`.
- [ ] Tapping a row edits it inline or in a bottom sheet (name, quantity, unit price).
- [ ] Swipe-to-delete has an **Undo** snackbar.
- [ ] At least 6 items fit on a 6.1" screen without scrolling.

### UI-4 · Faster assigning (P1)

**Done when:**
- [ ] A segmented control switches between **By item** (today's behaviour) and **By person**. In By person, the user picks a mate at the top, then taps items to give or take them for that mate.
- [ ] Mate chips scroll horizontally (`LazyRow`) instead of wrapping when there are more than 4 mates.
- [ ] **Uneven split** moves into each item's ⋮ menu instead of being always visible.

### UI-5 · Clean merchant names (P2)

**Done when:**
- [ ] On import, OCR names are title-cased and legal suffixes are removed: SRL, S.R.L., SA, S.A., LLC, Ltd. Example: "TRATTORIA ROMA SRL" → "Trattoria Roma".
- [ ] The user can still edit the name.
- [ ] Unit tests in `OcrReceiptMapperTest`.

### UI-6 · Shutter feedback (P2)

**Done when:**
- [ ] Taking a photo gives a short white flash over the preview plus a haptic. No flash with reduced motion.

---

## 8. Epic F: Functional fixes

### FIX-1 · Cancel a scan in progress (P0)

**Done when:**
- [ ] The "Reading your receipt…" overlay has a **Cancel** button.
- [ ] Cancel stops the Gemini request (cancels the coroutine), deletes the processed image and returns to the camera.
- [ ] Test: cancel during a fake slow request leaves no scan error and no saved image.

### FIX-2 · Scan error actions that do what they say (P0)

**Done when:**
- [ ] The error dialog offers **Try again** (re-sends the **same** photo, no re-picking), **Choose another photo** and **Enter manually**.
- [ ] "Try again" is hidden for errors a retry can't fix: missing key, invalid key, not a receipt.

### FIX-3 · Confirm before discarding a new check (P0)

**Done when:**
- [ ] Leaving the new-check flow (✕, or system Back on Scan) after at least one item or mate was entered asks: "Discard this check? Items and mates you added will be lost." with **Discard** and **Keep editing**.
- [ ] No dialog appears when nothing has been entered.

### FIX-4 · Undo instead of irreversible actions (P1)

**Done when:**
- [ ] Deleting a check removes it from the list immediately and shows "Check deleted · Undo" for about 5 s. The row is deleted for real only after the snackbar times out (deferred or soft delete).
- [ ] Removing a mate on Assign shows "Ana removed · Undo".
- [ ] The confirmation dialog for deleting a check is removed, since Undo replaces it.

### FIX-5 · One tip preset list (P0)

**Done when:**
- [ ] A single `TipPresets` constant (0, 5, 10, 15, 20 %) is used by both Profile and Summary.
- [ ] A 20% default selects "20%", not "Other".
- [ ] **Other** accepts either a percentage or a fixed amount.

### FIX-6 · Decimal quantities for weighed items (P1)

**Done when:**
- [ ] Quantities are stored as **thousandths** (`quantity_milli: Int`, where 1000 = 1). This is a DB migration.
- [ ] The line total stays the printed `total_price_minor`, which remains the source of truth for splitting.
- [ ] The Gemini schema uses `quantity: NUMBER`. The mapper accepts `0.352`.
- [ ] Review shows `0.352 × 190.00 = 66.88`. The stepper is replaced by a text field when the quantity isn't a whole number.
- [ ] Unit test using a canned Gemini answer for the Food Sud Est bill: 9 lines, total 305.70 RON, no mismatch warning. Use JSON only, not the photo, which contains personal data.

### FIX-7 · Ignore *suggested* tips (P1)

**Done when:**
- [ ] The prompt tells Gemini to ignore "suggested tip", "sugestie bacșiș" and "tips not included" lines.
- [ ] The mapper keeps a printed tip only when items + tip ≈ printed total.
- [ ] Otherwise Review shows the info note "This bill suggests a 17.00 RON tip. It wasn't added; set your tip on the next screen."
- [ ] Unit test with a canned answer for the Lacul Morii bill: total 123.00, suggested tip 17.00 → `tipMinor = 0`, plus the info note.

### FIX-8 · Camera permission permanently denied (P2)

**Done when:**
- [ ] When the system won't show the permission dialog again, the Scan screen shows **Open settings** (`ACTION_APPLICATION_DETAILS_SETTINGS`) instead of re-requesting.
- [ ] Gallery and manual entry stay available.

### FIX-9 · One-off events per screen (P2)

**Done when:**
- [ ] `NewReceiptViewModel` no longer shares one event `Channel` between four screens, so a snackbar can't be consumed by a screen that is animating out.
- [ ] Events become per-screen state that is cleared once handled.

### FIX-10 · Cancel button after scanning a bill (P0)

After a scan finishes, Review only has a back arrow. Leaving the check should be an explicit action.

**Done when:**
- [ ] Review (shown after a scan or a gallery pick) has a **Cancel** button in the bottom action area, next to **Continue**. It is a secondary style (text or outlined) with a 48 dp touch target.
- [ ] Cancel opens the same dialog as FIX-3 ("Discard this check? Items and mates you added will be lost.") with **Discard** and **Keep editing**.
- [ ] **Discard** clears the draft, deletes the processed bill image and returns to Home.
- [ ] The back arrow keeps its current meaning (one step back) and is unchanged.
- [ ] UI test: Cancel → dialog → **Discard** opens Home with no new check; **Keep editing** stays on Review.

---

## 9. Epic G: Edit saved checks, P1

### FEAT-1 · Edit a saved check (P1)

**Done when:**
- [ ] Receipt detail has **Edit** in the top bar. It opens Review → Assign → Summary pre-filled from the saved check (`ReceiptWithDetails.toDraft()` already exists).
- [ ] **Save changes** replaces items, mates and assignments in one transaction and keeps the receipt id, photo and creation date.
- [ ] Mates whose amount didn't change keep their paid status.
- [ ] If a paid mate's amount changes, they are marked unpaid and the user sees "Ana's share changed, so she's marked unpaid."
- [ ] Repository test covering both cases.

---

## 10. Epic H: Romanian language, P1

### L10N-1 · Strings in resources and Romanian translation (P1)

**Done when:**
- [ ] Every UI string is in `res/values/strings.xml`, with plurals for "1 mate / 2 mates". No user-facing literals remain in Kotlin.
- [ ] `values-ro/strings.xml` provides the Romanian translation, and the app follows the phone's language.
- [ ] Money is formatted for the locale in the UI ("53,35 lei" in Romanian), while Revolut links keep the integer minor-unit format (`amount=5335`).
- [ ] The payment message template has a Romanian default.

---

## 11. Epic I: Quality and docs

### QA-1 · Dark mode pass (P0)

**Done when:**
- [ ] Every screen is checked in dark mode on the emulator, and any token issue is fixed.
- [ ] Light and dark screenshots are in `docs/screenshots/`.

### QA-2 · Keep the app installed after device tests (P2)

**Done when:**
- [ ] AGP is configured to keep the APKs installed after `connectedDebugAndroidTest`, e.g. `android.injected.androidTest.leaveApksInstalledAfterRun=true` in `gradle.properties`.
- [ ] Verified that the app and its data survive a test run.

### QA-3 · Docs up to date (P0)

**Done when:**
- [ ] README has Login, Register, Profile, Summary and Detail screenshots.
- [ ] `PLAN.md` §4 shows schema v2 (users and FKs).
- [ ] `docs/DESIGN.md` describes the new paid indicator.

---

## 12. Suggested order

| Milestone | Tasks | Outcome |
|---|---|---|
| **M1: Accounts and profile** | AUTH-1…4, PROF-1…4, PAY-1…3, FIX-5 | Sign up, sign in, Profile icon, Revtag optional |
| **M2: Friends and paid** | FRND-1, FRND-2, UI-1, UI-2, FIX-3, FIX-10, QA-1 | No surprise friends, new settled seal, safe exit |
| **M3: Scanning that holds up** | FIX-1, FIX-2, FIX-6, FIX-7, FIX-8 | Cancel, real retry, Romanian weighed items, tip suggestions |
| **M4: Polish** | FEAT-1, FIX-4, UI-3, UI-4, UI-5, UI-6, FRND-3, FRND-4, FIX-9, AUTH-5, L10N-1, QA-2, QA-3 | Edit checks, Undo, faster editing, Romanian |

---

## 13. Out of scope

- Server-side accounts, password reset by email, and sync between devices. Upgrade path: Firebase Auth plus Firestore.
- Detecting Revolut payments automatically. CheckMate only builds links; "paid" stays a manual toggle.
- Bills paid by more than one person.
- Moving the Gemini key off the device through a backend proxy (documented as a known limitation in README §5).
