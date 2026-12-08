# CheckMate 🧾✅

**Smart receipt splitting for students and friend groups.** Photograph a restaurant bill, let AI read the items, tap who had what, and send every mate a Revolut payment link for exactly their share, tip included.

Native Android · Kotlin · Jetpack Compose · Room (SQLite) · Google Gemini · Hilt

| Home | Scan | Review | Assign |
|---|---|---|---|
| ![Home](docs/screenshots/1_home.png) | ![Scan](docs/screenshots/2_scan.png) | ![Review](docs/screenshots/3_review.png) | ![Assign](docs/screenshots/4_assign.png) |

The full architecture, database design and task list are in [PLAN.md](PLAN.md). The visual design ("guest check" palette, type, motion, accessibility review) is documented in [docs/DESIGN.md](docs/DESIGN.md).

---

## 1. Setup and running

### Requirements
- **Android Studio** with Android SDK **Platform 37**
- An emulator or phone running **Android 15 (API 35) or newer**
- A **Google Gemini API key** from https://aistudio.google.com/apikey (free tier is enough). Without one, the app still works with manual entry.

### Steps
1. Open this folder in Android Studio and let Gradle sync.
2. Create your local secrets file:
   ```bash
   cp .env.example .env
   ```
3. Open `.env` and paste your key:
   ```
   GEMINI_API_KEY=your-key-here
   GEMINI_MODEL=gemini-3.5-flash
   GEMINI_FALLBACK_MODEL=gemini-3.1-flash-lite
   ```
4. Press **Run ▶** (or `./gradlew installDebug`).
5. In the app, open **Settings ⚙**, enter your **Revtag** (Revolut username) and currency, then tap **Save**.

> `.env` is git-ignored. Never commit it. If you change it, rebuild the app: the values are read at build time.

---

## 2. How it works

```
Scan photo ─▶ Gemini reads items ─▶ Review & fix ─▶ Assign to mates ─▶ Totals + tip ─▶ Revolut requests ─▶ Saved in history
```

| # | Screen | What you do |
|---|---|---|
| 1 | **Home** | See past receipts, how much mates still owe you, search by place. Tap **Scan bill**. |
| 2 | **Scan** | Take a photo (CameraX), pick one from the gallery, or **enter the bill manually**. |
| 3 | **Review** | Fix anything the AI misread: place, date, currency, item names, quantities, prices. Warnings appear if the items don't add up to the printed total. |
| 4 | **Assign** | Add mates (saved friends appear as quick chips). Tap a mate on each item; tap several for shared items, or **Everyone**. **Uneven split?** sets weights like 2:1. |
| 5 | **Summary** | Pick a tip (0/5/10/15 % or a custom amount). See exactly what each person owes, send each one a **Request via Revolut**, or **Request all** in one group message. **Save receipt**. |
| 6 | **Receipt detail** | The saved bill with its photo. Flip **Paid** as money arrives, resend a request, or delete. |
| 7 | **Settings** | Revtag, currency, your name, default tip, message template, saved mates, AI status. |

All screens are Compose destinations in one `NavHost` ([CheckMateNavHost.kt](app/src/main/java/com/checkmate/ui/navigation/CheckMateNavHost.kt)), navigated with `onClick` handlers. Screens 2–5 share one `NewReceiptViewModel`, so the draft lives in memory and **nothing is written to the database until Save**.

---

## 3. Revolut payment links

Each mate gets a link in this format:

```
https://revolut.me/{revtag}?currency={currency}&amount={amount}
```

`amount` is an **integer in minor units** (value × 100, no decimals):

| Owed | Link |
|---|---|
| 10.00 RON | `https://revolut.me/raulal96w4?currency=RON&amount=1000` |
| 53.35 RON | `https://revolut.me/raulal96w4?currency=RON&amount=5335` |

How the link is built ([RevolutLinkBuilder.kt](app/src/main/java/com/checkmate/domain/RevolutLinkBuilder.kt)):
- The app stores **every amount as a whole number of bani/cents** (`Long`), never as a floating-point number, so `amount` is simply the stored value. Decimal input is converted with `BigDecimal(value).setScale(2, HALF_UP).movePointRight(2)`.
- The revtag is cleaned up: `@RaulAl96W4` → `raulal96w4`. Invalid revtags are rejected with a message in Settings.
- Only currencies with 2 decimal places are offered, so ×100 is always the correct minor unit. JPY, for example, is refused.
- The payer gets no link, and neither does anyone who owes 0.

The message text comes from an editable template with placeholders `{name} {merchant} {date} {amount} {currency} {items} {link}`. It is sent through Android's share sheet (WhatsApp, SMS, …) or copied to the clipboard.

### Fair splitting
[SplitCalculator.kt](app/src/main/java/com/checkmate/domain/SplitCalculator.kt) splits each item between the people assigned to it, then splits the tip **in proportion to what each person ordered**. Leftover bani are handed out with the *largest-remainder method*, so the parts **always add up exactly** to the bill (10.00 between three people is 3.34 / 3.33 / 3.33). Randomised tests check this rule over thousands of cases.

---

## 4. Database (Room / SQLite)

Seven tables, schema **version 3**. All money columns are `INTEGER` minor units. Every version's schema is exported to [app/schemas/](app/schemas), and the migrations 1→2 (accounts) and 2→3 (decimal quantities) are tested in `MigrationTest`.

```mermaid
erDiagram
    users ||--o{ receipts : "owns"
    users ||--o{ contacts : "saves"
    users ||--|| user_settings : "has"
    receipts ||--o{ items : "has"
    receipts ||--o{ mates : "split between"
    items ||--o{ item_assignments : "assigned via"
    mates ||--o{ item_assignments : "assigned via"
    contacts |o--o{ mates : "saved as"

    users {
        INTEGER id PK
        TEXT first_name
        TEXT last_name
        TEXT username "unique, NOCASE"
        TEXT email "unique, NOCASE"
        TEXT password_hash "PBKDF2"
        TEXT password_salt
        TEXT revtag "optional"
        INTEGER created_at
    }
    receipts {
        INTEGER id PK
        INTEGER user_id FK "CASCADE"
        TEXT merchant_name
        INTEGER receipt_date
        INTEGER created_at
        TEXT currency
        INTEGER subtotal_minor
        INTEGER tip_minor
        REAL tip_percent
        INTEGER total_minor
        TEXT image_path
        TEXT ocr_raw_json
        TEXT note
    }
    items {
        INTEGER id PK
        INTEGER receipt_id FK "CASCADE"
        TEXT name
        INTEGER quantity_milli "1000 = 1"
        INTEGER unit_price_minor
        INTEGER total_price_minor
        INTEGER position
    }
    mates {
        INTEGER id PK
        INTEGER receipt_id FK "CASCADE"
        INTEGER contact_id FK "SET NULL"
        TEXT display_name
        INTEGER is_payer
        INTEGER subtotal_minor
        INTEGER tip_share_minor
        INTEGER amount_owed_minor
        INTEGER is_paid
        INTEGER paid_at
    }
    item_assignments {
        INTEGER item_id PK, FK "CASCADE"
        INTEGER mate_id PK, FK "CASCADE"
        INTEGER share_weight
    }
    contacts {
        INTEGER id PK
        INTEGER user_id FK "CASCADE"
        TEXT name "unique per user"
        TEXT phone
        TEXT color_hex
        INTEGER last_used_at
    }
    user_settings {
        INTEGER id PK
        INTEGER user_id FK "CASCADE, unique"
        TEXT currency
        REAL default_tip_percent
        TEXT message_template "empty = default for the language"
    }
```

- **Accounts are local.** Passwords are stored only as a salted PBKDF2-HMAC-SHA256 hash. Every query is scoped to the signed-in user; deleting the account cascades to all of that user's checks, friends and settings, and deletes their bill photos.
- **`item_assignments`** is the many-to-many link between items and mates. One shared item has one row per person, and `share_weight` allows uneven splits.
- **`quantity_milli`** stores quantities in thousandths, so weighed items (`0.352 × 190.00 = 66.88`) are exact. The printed line total is what gets split.
- Deleting a check **cascades** to its items, mates and assignments, and its photo is deleted too (after the 5-second Undo window). Deleting a saved friend sets `contact_id` to NULL, so old checks keep the name.
- A check is saved, and edited, in **one transaction**: either everything is written or nothing is. Editing keeps the check's id, photo and creation date.

---

## 5. AI receipt reading and API-key security

- The photo is turned upright, shrunk to at most 1600 px and saved as JPEG ([ImageProcessor.kt](app/src/main/java/com/checkmate/util/ImageProcessor.kt)), then sent to the **Gemini `generateContent` REST API** with a strict JSON schema ([GeminiReceiptParser.kt](app/src/main/java/com/checkmate/data/remote/GeminiReceiptParser.kt)).
- Prices come back as **text**, so rounding errors can't creep in. They are then parsed with `BigDecimal`, and both `12,50` and `1.234,50` are understood.
- **Resilience:** each call is capped at 45 s. If the main model is overloaded (503/429), times out or has been retired, the app retries once on `GEMINI_FALLBACK_MODEL`. Every failure shows a clear message, and manual entry is always available.

### How the key stays out of the code
1. The key lives only in the local **`.env`** file, which is **git-ignored**. [.env.example](.env.example) (no real values) is committed instead.
2. At build time, [app/build.gradle.kts](app/build.gradle.kts) reads `.env` and generates `BuildConfig.GEMINI_API_KEY`. **No key is written anywhere in `src/`**.
3. The key is sent as the `x-goog-api-key` **header**, not in the URL. Debug network logs show it as `██`, and image data is never logged.

> **Limitation:** a key compiled into an APK can still be extracted by decompiling it. This setup keeps the secret out of source control, which is what the lab requires. A production app would route the call through a small backend (or Firebase AI Logic with App Check), so the key never ships to phones.

---

## 6. Tests

```bash
./gradlew testDebugUnitTest             # 74 JVM tests: money, split, Revolut links, messages, OCR mapping, Gemini errors
./gradlew connectedDebugAndroidTest     # 17 on-device tests: Room schema, cascades, transactions, image processing, UI components
```

### Release build
```bash
./gradlew assembleRelease   # R8-minified APK (~4.8 MB) → app/build/outputs/apk/release/app-release.apk
```
The release build is signed with the local debug key so it can be installed for the demo. It was checked on an emulator, including a real Gemini scan with R8 enabled.

There is also a **live** test that sends a generated receipt to the real Gemini API. It is skipped unless you ask for it, so normal test runs don't use your quota:

```bash
./gradlew testDebugUnitTest -Pcheckmate.live=true --tests '*GeminiLiveTest*'
```

---

## 7. Project structure

```
app/src/main/java/com/checkmate/
├── MainActivity.kt, CheckMateApp.kt   single Activity + Hilt
├── config/        AppConfig, GeminiConfig (values from .env via BuildConfig)
├── data/
│   ├── db/        CheckMateDatabase, entity/ (6 tables), dao/, relation/
│   ├── remote/    Gemini API, DTOs, prompt/schema, parser, OCR mapper
│   └── repository/ Receipt-, Settings-, ContactRepository
├── domain/        SplitCalculator, RevolutLinkBuilder, PaymentMessageBuilder, model/
├── di/            Hilt modules (database, network)
├── ui/            navigation/, home/, newreceipt/ (scan, review, assign, summary), detail/, settings/, components/, theme/
└── util/          ImageProcessor, Dates, ShareUtils, Clock
```

## 8. Lab requirements checklist

| Requirement | Where |
|---|---|
| 3–5+ screens with working navigation | 7 Compose screens, [CheckMateNavHost.kt](app/src/main/java/com/checkmate/ui/navigation/CheckMateNavHost.kt) |
| Local data persistence | Room database `checkmate.db`, receipts survive restarts |
| Database schema design | 6 tables with primary keys, foreign keys and indices ([section 4](#4-database-room--sqlite), [app/schemas/](app/schemas)) |
| Revolut deep link with minor-unit amount | [RevolutLinkBuilder.kt](app/src/main/java/com/checkmate/domain/RevolutLinkBuilder.kt) + [tests](app/src/test/java/com/checkmate/domain/RevolutLinkBuilderTest.kt) |
| API key from `.env`, never hardcoded | [app/build.gradle.kts](app/build.gradle.kts), [.gitignore](.gitignore), [.env.example](.env.example) |
