# CheckMate: Architecture & Implementation Plan (`PLAN.md`)

## 0. Context

CheckMate is a smart receipt-splitting Android app for students and friend groups, built for a university Mobile lab. The user photographs a restaurant bill. Google Gemini (vision) pulls out the line items. The user adds "mates" and assigns items to them. The app then works out each person's share, with the tip split in proportion to what each person ordered, and builds a Revolut payment-request message with a deep link for each mate. Every receipt is saved in a local Room database so it can be viewed later in the history.

**Lab constraints covered**

| Requirement | How it is met |
|---|---|
| 3–5+ screens with working navigation | 7 Compose screens behind a `NavHost`. Navigation is triggered by `onClick` handlers (§2) |
| Local data persistence | Room (SQLite) for all domain data. DataStore is not used, so settings live in Room too (§4) |
| Database schema design | 6 tables with PKs, FKs, indices and cascade rules (§4) |
| Revolut deep link | `RevolutLinkBuilder` with a strict minor-unit amount (§5) |
| AI key from `.env` | Gradle reads `.env` at build time and writes it into `BuildConfig`. Nothing is hardcoded and `.env` is git-ignored (§6) |

**Tech stack**

- Kotlin 2.x, Jetpack Compose (Material 3), single-Activity architecture, Navigation-Compose
- MVVM + Repository; Kotlin Coroutines/Flow; Hilt for DI
- Room (KSP) for persistence
- CameraX for capture and the Photo Picker for gallery import
- Retrofit + OkHttp + kotlinx.serialization to call the Gemini REST API
- Coil for loading images; JUnit4 + Turbine + Room in-memory tests
- minSdk 35 (Android 15), compileSdk/targetSdk 37; AGP 9.4.1 (built-in Kotlin), Kotlin 2.4.21, Gradle 9.6.0

---

## 1. End-to-End Data Flow

```
[Camera / Gallery] ──image──▶ ImageProcessor (rotate, downscale ≤1600px, JPEG q85, save to filesDir/receipts/)
        │
        ▼
GeminiReceiptParser ──POST generateContent (image base64 + prompt + JSON schema)──▶ Gemini API
        │◀──────────── JSON: { merchant, date, currency, items[{name, qty, unitPrice, totalPrice}], subtotal, tax, tip, total }
        ▼
ReceiptDraft (in-memory, ViewModel scoped to the "new receipt" nav graph)
        │  user edits/fixes items  ──▶  ReviewItemsScreen
        │  user adds mates + assigns items  ──▶  AssignScreen
        ▼
SplitCalculator (pure Kotlin, all money in Long minor units)
        │  → per-mate subtotal, tip share, total owed
        ▼
SummaryScreen ──"Save"──▶ ReceiptRepository.saveReceipt() (single Room @Transaction)
        │
        ├─▶ RevolutLinkBuilder(revtag, currency, owedMinor) → https://revolut.me/{revtag}?currency=RON&amount=1000
        └─▶ PaymentMessageBuilder → Android share sheet (Intent.ACTION_SEND) / copy to clipboard
```

**Key rules**

1. **Money is never a `Double`.** Gemini's decimal strings are parsed with `BigDecimal` and converted straight to `Long` minor units (cents/bani). Every calculation runs on `Long`.
2. **The draft lives in memory until the user saves.** A shared `NewReceiptViewModel` is scoped to the nested `new_receipt` nav graph. If the user abandons the flow, nothing is written to the database. The draft survives configuration changes, and `SavedStateHandle` stores the image path.
3. **Gemini only proposes.** The user can always edit, add or delete items on the Review screen, and can also enter a receipt by hand ("Skip scan" button) when they are offline or the parse fails.

---

## 2. Screens & Navigation Map

| # | Route | Screen | Purpose | Main `onClick` navigation |
|---|---|---|---|---|
| 1 | `home` | **HomeScreen** | History list of saved receipts (merchant, date, total, paid-progress chip), search, and a total-owed-to-me banner | FAB "Scan bill" → `scan`; tap a row → `receipt/{id}`; gear icon → `settings` |
| 2 | `scan` | **ScanScreen** | CameraX preview, shutter, gallery import, "Enter manually" | Shutter / pick → (parsing spinner) → `review`; "Enter manually" → `review` (empty) |
| 3 | `review` | **ReviewItemsScreen** | Editable list of extracted items (name, qty, price), merchant/date/currency fields, a subtotal check against the printed total with a mismatch warning | "Next" → `assign`; Back → `scan` |
| 4 | `assign` | **AssignScreen** | Add mates (pick from saved contacts or type a new name). The payer ("Me") is added automatically. Tap item chips to assign them to one or more mates; a shared item is split evenly | "Next" → `summary` (enabled only when every item is assigned) |
| 5 | `summary` | **SummaryScreen** | Tip input (% presets 0/5/10/15 or a fixed amount), per-mate breakdown, a "Request" button per mate that opens the share sheet, "Save" | "Save" → saves to DB → `receipt/{id}`, clearing `new_receipt` from the back stack |
| 6 | `receipt/{id}` | **ReceiptDetailScreen** | A saved receipt: image thumbnail, items, mates, amounts, a "Paid" toggle per mate, resend request, delete | Back → `home`; "Resend" → share sheet |
| 7 | `settings` | **SettingsScreen** | Revtag, currency (ISO-4217 dropdown, default RON), display name, default tip %, message template, "Manage saved mates" | "Save" → back to `home` |

Screens 2–5 sit inside a nested graph called `new_receipt` that shares a single `NewReceiptViewModel`. If the user taps "Scan bill" before a revtag is set, the app shows a dialog that sends them to `settings`.

```
home ──FAB──▶ [new_receipt: scan ─▶ review ─▶ assign ─▶ summary] ──save──▶ receipt/{id}
  │                                                                         ▲
  ├──row tap───────────────────────────────────────────────────────────────┘
  └──gear──▶ settings
```

---

## 3. Package Structure

```
app/src/main/java/com/checkmate/
├── CheckMateApp.kt                 (@HiltAndroidApp)
├── MainActivity.kt                 (single Activity, sets NavHost)
├── navigation/  CheckMateNavHost.kt, Routes.kt
├── data/
│   ├── db/        CheckMateDatabase.kt, Converters.kt
│   │   ├── entity/  ReceiptEntity, ItemEntity, MateEntity, ItemAssignmentEntity, ContactEntity, UserSettingsEntity
│   │   └── dao/     ReceiptDao, ItemDao, MateDao, ContactDao, SettingsDao
│   ├── remote/    GeminiApi.kt (Retrofit), GeminiDtos.kt, GeminiReceiptParser.kt, ApiKeyInterceptor.kt
│   └── repository/ ReceiptRepository.kt, SettingsRepository.kt, ContactRepository.kt
├── domain/
│   ├── model/     ReceiptDraft, DraftItem, DraftMate, MateShare, Money.kt
│   ├── SplitCalculator.kt
│   ├── RevolutLinkBuilder.kt
│   └── PaymentMessageBuilder.kt
├── di/            DatabaseModule, NetworkModule
├── ui/
│   ├── theme/
│   ├── components/ (MoneyText, MateAvatar, ItemRow, …)
│   ├── home/ scan/ review/ assign/ summary/ detail/ settings/   (Screen + ViewModel each)
└── util/          ImageProcessor.kt, ShareUtils.kt
```

---

## 4. Database Schema (Room / SQLite)

Database `checkmate.db`, **version 3**, `exportSchema = true` (JSON for every version in `app/schemas/`).
Migrations are explicit and tested (`MigrationTest`):

| Version | Change |
|---|---|
| 1 | First release: receipts, items, mates, item_assignments, contacts, singleton user_settings |
| 2 | Local accounts: new `users` table; `receipts`, `contacts` and `user_settings` get `user_id` (FK → users, ON DELETE CASCADE). The first account created on the phone claims the data from before accounts. Revtag moves from settings to the user |
| 3 | Decimal quantities: `items.quantity` (whole units) → `items.quantity_milli` (thousandths, 1000 = 1) |

Every query is scoped to the signed-in user (`WHERE user_id = :userId`). Money is always INTEGER minor units (bani/cents).

### 4.1 `users`
| Column | Type | Constraints |
|---|---|---|
| `id` | INTEGER | **PK**, autoGenerate |
| `first_name`, `last_name` | TEXT | NOT NULL |
| `username` | TEXT | NOT NULL, COLLATE NOCASE, **unique** |
| `email` | TEXT | NOT NULL, COLLATE NOCASE, **unique** |
| `password_hash`, `password_salt` | TEXT | NOT NULL (PBKDF2-HMAC-SHA256, 120 000 iterations, 16-byte salt) |
| `revtag` | TEXT | NULL (optional; stored without `@`) |
| `created_at` | INTEGER | NOT NULL |

### 4.2 `receipts`
| Column | Type | Constraints |
|---|---|---|
| `id` | INTEGER | **PK**, autoGenerate |
| `user_id` | INTEGER | **FK → users.id ON DELETE CASCADE**, indexed |
| `merchant_name` | TEXT | NOT NULL (cleaned on import: "TRATTORIA ROMA SRL" → "Trattoria Roma") |
| `receipt_date` | INTEGER | NOT NULL (epoch millis), indexed |
| `created_at` | INTEGER | NOT NULL (kept when the check is edited) |
| `currency` | TEXT | NOT NULL (ISO-4217, e.g. `RON`) |
| `subtotal_minor` | INTEGER | NOT NULL (sum of items) |
| `tip_minor` | INTEGER | NOT NULL, default 0 |
| `tip_percent` | REAL | NULL (stored if the user chose a %) |
| `total_minor` | INTEGER | NOT NULL (subtotal + tip) |
| `image_path` | TEXT | NULL (internal file path) |
| `ocr_raw_json` | TEXT | NULL (raw Gemini answer, for debugging) |
| `note` | TEXT | NULL |

### 4.3 `items`
| Column | Type | Constraints |
|---|---|---|
| `id` | INTEGER | **PK**, autoGenerate |
| `receipt_id` | INTEGER | **FK → receipts.id ON DELETE CASCADE**, indexed |
| `name` | TEXT | NOT NULL |
| `quantity_milli` | INTEGER | NOT NULL, default 1000 (thousandths: 352 = 0.352 kg) |
| `unit_price_minor` | INTEGER | NOT NULL |
| `total_price_minor` | INTEGER | NOT NULL (line total as printed; this is what gets split) |
| `position` | INTEGER | NOT NULL (display order) |

### 4.4 `mates`  (people in one check)
| Column | Type | Constraints |
|---|---|---|
| `id` | INTEGER | **PK**, autoGenerate |
| `receipt_id` | INTEGER | **FK → receipts.id ON DELETE CASCADE**, indexed |
| `contact_id` | INTEGER | **FK → contacts.id ON DELETE SET NULL**, NULL, indexed (set only for saved friends) |
| `display_name` | TEXT | NOT NULL (copied so history survives deleting the friend) |
| `is_payer` | INTEGER (bool) | NOT NULL, default 0 (the app user, owes nothing) |
| `subtotal_minor` | INTEGER | NOT NULL (computed at save) |
| `tip_share_minor` | INTEGER | NOT NULL |
| `amount_owed_minor` | INTEGER | NOT NULL |
| `is_paid` | INTEGER (bool) | NOT NULL, default 0 |
| `paid_at` | INTEGER | NULL |

Unique index: (`receipt_id`, `display_name`).

### 4.5 `item_assignments`  (junction table, M:N items ↔ mates)
| Column | Type | Constraints |
|---|---|---|
| `item_id` | INTEGER | **PK part**, **FK → items.id ON DELETE CASCADE** |
| `mate_id` | INTEGER | **PK part**, **FK → mates.id ON DELETE CASCADE**, indexed |
| `share_weight` | INTEGER | NOT NULL, default 1 (uneven splits, e.g. 2 : 1) |

Composite **PK (`item_id`, `mate_id`)**.

### 4.6 `contacts`  (saved friends; only saved on purpose)
| Column | Type | Constraints |
|---|---|---|
| `id` | INTEGER | **PK**, autoGenerate |
| `user_id` | INTEGER | **FK → users.id ON DELETE CASCADE**, indexed |
| `name` | TEXT | NOT NULL; **unique per user** (`user_id`, `name`) |
| `phone` | TEXT | NULL |
| `color_hex` | TEXT | NOT NULL (avatar colour) |
| `last_used_at` | INTEGER | NOT NULL (recent friends first) |

### 4.7 `user_settings`  (one row per user)
| Column | Type | Constraints |
|---|---|---|
| `id` | INTEGER | **PK**, autoGenerate |
| `user_id` | INTEGER | **FK → users.id ON DELETE CASCADE**, **unique** |
| `currency` | TEXT | NOT NULL (default `RON`) |
| `default_tip_percent` | REAL | NOT NULL (one of 0/5/10/15/20, `TipPresets`) |
| `message_template` | TEXT | NOT NULL (empty = the default template for the phone's language) |

The row is created when the account is registered.

### 4.8 Relations & ER summary
```
users 1───* receipts 1───* items 1───* item_assignments *───1 mates *───1 receipts
users 1───* contacts 1───* mates (optional link, SET NULL)
users 1───1 user_settings
```
Deleting a user deletes everything of theirs (CASCADE), and the app deletes their bill photos.
Room relation POJOs: `ReceiptWithDetails { receipt, items: List<ItemWithAssignments>, mates: List<MateEntity> }`, loaded with `@Transaction @Query`.

**Key DAO / repository methods**
- `ReceiptDao.observeSummaries(userId, query): Flow<List<ReceiptSummary>>` (paid/total counts and what is still owed per check)
- `ReceiptDao.observeById(userId, id): Flow<ReceiptWithDetails?>`
- `ReceiptRepository.saveReceipt(draft, shares): Long` — one transaction: receipt → items → mates → assignments
- `ReceiptRepository.updateReceipt(id, draft, shares)` — edit a saved check in one transaction; keeps id, photo and creation date; a paid mate keeps that status only if their amount is unchanged
- `MateDao.setPaid(mateId, paid, timestamp)`
- `ReceiptRepository.deleteReceipt(id)` cascades to everything below it and deletes the photo; the UI defers it 5 s for Undo (`PendingReceiptDeletes`)
- `ContactDao.observeBalances(userId)` / `observeChecks(userId, contactId)` — what each friend still owes, and their checks

---

## 5. Split Calculation & Revolut Integration

### 5.1 `SplitCalculator` (pure function, unit-tested)
Input: items (each with `totalMinor` and its assignees with weights), mates, and `tipMinor`.
1. **Item shares:** each item's `totalMinor` is divided among its assignees in proportion to `share_weight`. Rounding uses the **largest-remainder method**, so the shares always add up exactly to the item price (e.g. 1000 split 3 ways → 334/333/333).
2. **Mate subtotal** = the sum of that mate's item shares.
3. **Tip:** `tipMinor` either comes from a % (`round(subtotal × pct / 100)`) or is entered as a fixed amount. Each mate gets `tipMinor × mateSubtotal / subtotal`, again using largest-remainder so the parts add up exactly to `tipMinor`.
4. **Amount owed** = mate subtotal + tip share. For the payer, `is_payer = true` and they get no payment link.
5. **Invariant:** the sum of all mates' totals equals `subtotal + tip`. A unit test asserts this.

### 5.2 `RevolutLinkBuilder`
```kotlin
object RevolutLinkBuilder {
    private val REVTAG = Regex("^[a-z0-9._]{3,32}$")   // revtag charset, lower-cased

    /** amountMajor e.g. BigDecimal("10.00") → 1000 */
    fun toMinorUnits(amountMajor: BigDecimal): Long =
        amountMajor.setScale(2, RoundingMode.HALF_UP)
                   .movePointRight(2)          // value × 100
                   .longValueExact()

    fun build(revtag: String, currency: String, amountMinor: Long): String {
        val tag = revtag.trim().removePrefix("@").lowercase()
        require(REVTAG.matches(tag)) { "Invalid revtag" }
        val cur = currency.trim().uppercase()
        require(runCatching { java.util.Currency.getInstance(cur) }.isSuccess) { "Invalid currency" }
        require(amountMinor > 0) { "Amount must be positive" }
        return Uri.Builder().scheme("https").authority("revolut.me")
            .appendPath(tag)
            .appendQueryParameter("currency", cur)
            .appendQueryParameter("amount", amountMinor.toString())   // integer, no decimals
            .build().toString()
    }
}
```
- Because every amount is already stored as a `Long` in minor units, `amount` is simply `amount_owed_minor`. `toMinorUnits()` is used wherever a decimal major-unit value comes in (Gemini output, user input).
- **Examples (unit tests):** 10.00 RON → `https://revolut.me/raulal96w4?currency=RON&amount=1000`. 23.5 → `2350`. 0.07 → `7`. 12.345 → `1235` (rounds half-up). An input of `@RaulAl96W4` is normalised to `raulal96w4`.
- The spec fixes ×100 for every currency. This is right for RON/EUR/USD/GBP, and the 3-letter currency dropdown is limited to 2-decimal currencies so the rule always holds.
- In a pure JVM unit test, `Uri` would need Robolectric. To avoid that, the plain string is built with `URLEncoder` in a `buildString` path, and `Uri` is used only as an optional check.

### 5.3 `PaymentMessageBuilder`
The default template is stored in `user_settings.message_template` and can be edited in Settings:
```
Hey {name}! 🧾 Your share from {merchant} ({date}) is {amount} {currency}
({items}). Tap to pay me on Revolut: {link}
— sent with CheckMate
```
- Placeholders are replaced with plain string substitution. `{items}` is a short list such as "Pizza, ½ Wine".
- Delivery uses `Intent.ACTION_SEND` (text/plain) wrapped in `Intent.createChooser`, so the user picks WhatsApp, Messenger, SMS and so on. There is also a "Copy" button that uses `ClipboardManager`, and a "Request all" button that builds a single combined message for a group chat.
- If the revtag is empty, the "Request" buttons are disabled and a snackbar shows "Set your Revtag in Settings" with an action that opens Settings.

---

## 6. Gemini AI/OCR Integration & API-Key Security

### 6.1 `.env` → `BuildConfig` (key never in source code)
**Files**
- `/.env` holds the key and is **git-ignored**:
  ```
  GEMINI_API_KEY=your_key_here
  GEMINI_MODEL=gemini-3.5-flash
  GEMINI_FALLBACK_MODEL=gemini-3.1-flash-lite
  ```
- `/.env.example` is committed. It has the same keys with empty values and documents the setup.
- `.gitignore` gets `.env`, `local.properties`, `*.keystore` and `/app/schemas` is *kept*.

**`app/build.gradle.kts`**
```kotlin
import java.util.Properties

val envProps = Properties().apply {
    val f = rootProject.file(".env")
    if (f.exists()) f.inputStream().use { load(it) }      // KEY=VALUE format is .properties-compatible
}
fun env(key: String, default: String = ""): String =
    envProps.getProperty(key) ?: System.getenv(key) ?: default   // CI fallback to real env vars

android {
    buildFeatures { buildConfig = true; compose = true }
    defaultConfig {
        buildConfigField("String", "GEMINI_API_KEY", "\"${env("GEMINI_API_KEY")}\"")
        buildConfigField("String", "GEMINI_MODEL", "\"${env("GEMINI_MODEL", "gemini-3.5-flash")}\"")
    }
}
```
- The code reads only `BuildConfig.GEMINI_API_KEY`, so no literal key appears anywhere in `src/`.
- `ApiKeyInterceptor` adds the header `x-goog-api-key: <key>`. The key goes in a header rather than the query string, so it doesn't end up in URL logs.
- The OkHttp logging interceptor is turned on only in `debug` builds, set to `Level.HEADERS`, and `redactHeader("x-goog-api-key")` hides the key.
- If the key is blank at runtime, the Scan screen shows "AI key missing, see README", and manual entry still works.
- **Honest limitation (for the report):** a value compiled into an APK can be pulled out by decompiling it. The `.env` approach keeps the secret out of source control, which is what the lab requires. For production, the call would go through a small backend proxy or Firebase AI Logic with App Check, so the key never ships to the device. Release builds also enable R8 minification.

### 6.2 Gemini request
- Endpoint: `POST https://generativelanguage.googleapis.com/v1beta/models/{GEMINI_MODEL}:generateContent`
- Body: `contents[0].parts = [ {inline_data: {mime_type: "image/jpeg", data: <base64>}}, {text: PROMPT} ]`
- `generationConfig`: `temperature: 0`, `responseMimeType: "application/json"`, `responseSchema` =
  ```json
  { "type":"OBJECT", "properties":{
      "merchant":{"type":"STRING"}, "date":{"type":"STRING"}, "currency":{"type":"STRING"},
      "items":{"type":"ARRAY","items":{"type":"OBJECT","properties":{
          "name":{"type":"STRING"}, "quantity":{"type":"INTEGER"},
          "unit_price":{"type":"STRING"}, "total_price":{"type":"STRING"}},
          "required":["name","total_price"]}},
      "subtotal":{"type":"STRING"}, "tax":{"type":"STRING"}, "tip":{"type":"STRING"}, "total":{"type":"STRING"}},
    "required":["items"] }
  ```
  Prices come back as **strings** so that floating-point rounding can't creep in. They are parsed with `BigDecimal` after normalising the separator (`"12,50"` → `"12.50"`).
- PROMPT (summary): "Extract every purchased line item from this receipt. Exclude subtotal/total/tax/payment lines. Return prices exactly as printed using '.' as decimal separator. If a field is unreadable, omit it."
- **Robustness:** each call is capped at 45s (`callTimeout`). If Gemini is overloaded (5xx/429), times out, or the model is retired, the request is retried once on `GEMINI_FALLBACK_MODEL` (or on the same model after a pause if no fallback is set). Failures map to a sealed `ParseResult { Success(draft), Error(type) }`, which drives the UI states (offline / invalid key / unreadable image / quota). The Review screen flags a warning when the sum of items doesn't match the `subtotal`.
- Images are downscaled before upload to save quota and time, and the request runs on `Dispatchers.IO` inside `viewModelScope`.
- Permissions: `INTERNET` and `CAMERA`, with the camera permission requested at runtime. Gallery import uses the Photo Picker, which needs no storage permission.

---

## 7. Extra Features (nice-to-have, ordered by value)
1. **Paid tracking:** a "Paid" toggle per mate, and Home shows the paid count (e.g. 2/4) plus a total-still-owed-to-me banner.
2. **Saved contacts:** quick-add chips for recent friends on the Assign screen.
3. **Shared items with weights:** long-press an assignment to set its weight (e.g. 2:1).
4. **Manual-entry fallback**, for when the user is offline or has no API key.
5. **Request all:** one combined group-chat message.
6. **Dark mode and dynamic colour** (Material You).
7. *Stretch:* swipe-to-delete on history with an Undo snackbar, search/filter by merchant, CSV export of history.

---

## 8. Dependencies (version catalog `gradle/libs.versions.toml`)
Compose BOM, material3, material-icons-extended, activity-compose, navigation-compose, lifecycle-viewmodel-compose / runtime-compose, hilt-android + hilt-navigation-compose (KSP), room-runtime/ktx/compiler (KSP), retrofit, okhttp + logging-interceptor, kotlinx-serialization-json + retrofit converter, camera-core/camera2/lifecycle/view, coil-compose. Test libraries: junit, kotlinx-coroutines-test, turbine, room-testing, androidx-test-ext, compose-ui-test.

---

## 9. Step-by-Step Implementation Task List

**Phase A: Project setup**
1. Create the Android Studio project `CheckMate` (Empty Compose Activity, package `com.checkmate`, minSdk 35, targetSdk 37) inside `Lab Mobile/`.
2. Add the version catalog, plugins (KSP, Hilt, kotlinx-serialization) and dependencies.
3. Add `.env.example`, `.gitignore` entries, the `.env` loading and the `buildConfigField`s. Check that `BuildConfig.GEMINI_API_KEY` resolves.
4. Set up Hilt (`CheckMateApp`, `@AndroidEntryPoint MainActivity`) and the theme.

**Phase B: Data layer**
5. Write the six Room entities with FKs and indices, plus `Converters`.
6. Write the DAOs and relation POJOs (`ReceiptWithDetails`, `ItemWithMates`, `ReceiptSummary`).
7. Write `CheckMateDatabase` with the settings seed callback and `exportSchema`, plus `DatabaseModule`.
8. Write the repositories (`ReceiptRepository.saveReceipt` as a transaction, `SettingsRepository`, `ContactRepository`).
9. Write instrumented DAO tests (in-memory database): cascade delete, singleton settings, save/load round trip.

**Phase C: Domain logic (pure Kotlin, TDD)**
10. Add `Money.kt` helpers (`BigDecimal` ↔ minor units, formatting with the currency symbol).
11. Write `SplitCalculator` with largest-remainder rounding, plus unit tests (even splits, 3-way remainder, weighted shares, proportional tip, sum invariant).
12. Write `RevolutLinkBuilder` with unit tests (the 10.00 → 1000 example, revtag normalisation, invalid input).
13. Write `PaymentMessageBuilder` with unit tests.

**Phase D: AI/OCR**
14. Write the Gemini DTOs, the Retrofit `GeminiApi`, `ApiKeyInterceptor` and `NetworkModule` (debug logging with the key redacted).
15. Write `ImageProcessor` (EXIF rotation, downscale, compress, save to `filesDir`).
16. Write `GeminiReceiptParser`: build the request, parse the JSON into a `ReceiptDraft`, and map errors. Add a unit test against a canned JSON response using a fake API.

**Phase E: UI and navigation**
17. Set up `Routes` and `CheckMateNavHost`, including the nested `new_receipt` graph with a shared `NewReceiptViewModel`.
18. Build SettingsScreen and its ViewModel (revtag validation, currency dropdown, template editor, saved mates).
19. Build HomeScreen (history list, empty state, FAB, owed banner).
20. Build ScanScreen (CameraX preview + capture, Photo Picker, permission handling, loading/error states, manual entry).
21. Build ReviewItemsScreen (editable item rows, add/delete, totals check).
22. Build AssignScreen (add mates or contacts, item ↔ mate chip assignment, weights).
23. Build SummaryScreen (tip controls, per-mate cards, Request/Copy/Request-all, Save).
24. Build ReceiptDetailScreen (details, paid toggles, resend, delete with confirmation).

**Phase F: Polish and hand-in**
25. Add error/empty states, content descriptions, dark-mode check, and an app icon.
26. Write a README with setup steps (copy `.env.example` → `.env`, add the key, run), screenshots and an ER diagram.
27. Final check (see §10) and a release build with R8.

---

## 10. Verification
- **Unit tests** (`./gradlew test`): SplitCalculator, RevolutLinkBuilder (including the exact link `https://revolut.me/raulal96w4?currency=RON&amount=1000` for 10.00 RON), PaymentMessageBuilder, and Gemini JSON parsing.
- **Instrumented tests** (`./gradlew connectedAndroidTest` on an emulator): Room DAOs, cascade rules, the settings singleton, and a Compose navigation smoke test (Home → Scan → Review → Assign → Summary → Detail).
- **Manual end-to-end on an emulator or device:**
  1. Set the revtag and RON in Settings, then restart the app and confirm they were kept.
  2. Scan a real receipt and check the extracted items. Edit one.
  3. Add 3 mates, share one item between two of them, and set a 10% tip. Check that the totals add up to the bill + tip.
  4. Tap Request, then check the share sheet text and that the link opens the Revolut page with the right amount.
  5. Save, then confirm the receipt shows in History after a restart. Toggle Paid, then delete and confirm the cascade.
  6. Remove the key from `.env`, rebuild, and check that the friendly error appears and manual entry still works.
- **Security check:** `git grep -i "AIza"` returns nothing, `.env` is not tracked, and the debug logs show the key header redacted.

---

## 11. Implementation Notes (what changed while building)

The app was built following this plan; these are the deliberate differences, with the reason for each.

| Area | Plan said | Built as | Why |
|---|---|---|---|
| SDK levels | minSdk 26 | **minSdk 35, target/compile 37** | Lab target is Android 15+ / API 37. |
| Gemini model | `gemini-2.5-flash` | **`gemini-3.5-flash`** + **`GEMINI_FALLBACK_MODEL=gemini-3.1-flash-lite`** | 2.5 Flash is no longer available to new API users; under load the main model returned 503/timeouts, so a second model is tried automatically. |
| Timeouts | 30 s connect / 60 s read, retry once | **45 s `callTimeout`** per call, one retry on the fallback model | A read timeout alone let one call hang ~7 minutes; the total cap keeps the worst case ≈ 90 s. |
| Error types | offline / invalid key / unreadable / quota | + **`TIMEOUT`**, **`MODEL_UNAVAILABLE`** | Clearer messages (a timeout is not "offline"). |
| EXIF rotation | `androidx.exifinterface` | **`ImageDecoder`** (built-in) | On API 28+ ImageDecoder applies EXIF orientation itself; one dependency fewer. |
| Payment-link currency | Settings currency | **The receipt's own currency** (defaults to Settings) | Amount and currency in the link must match the bill, e.g. when abroad. |
| Relation POJO | `ItemWithMates` | **`ItemWithAssignments`** | Keeps the `share_weight` of each assignment. |
| `Converters.kt` | planned | **not needed** | All dates are stored as epoch millis (`Long`), so no type converters. |
| Release signing | — | release build signed with the **debug key** | Lets the R8-minified APK be installed for the demo; a store release would use its own keystore. |
| Extra tests | — | **opt-in live Gemini test** (`-Pcheckmate.live=true`) | Proves the real API + key work without spending quota on every test run. |

**Test status:** 73 JVM unit tests + 14 instrumented tests pass; the full flow (Settings → Scan via Gemini → Review → Assign → Summary → Revolut share → Save → History → Paid toggle) was exercised manually on an API 37 emulator.
