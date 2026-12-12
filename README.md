# SMART EXPENSE PRO

An offline-only, multi-user expense and business-finance app for Android, built with Kotlin and Jetpack Compose (Material 3). It is designed for small Indian businesses. It handles GST and Indian number formatting (₹1,23,456.00) and works in English, हिन्दी and ગુજરાતી.

> **Build status (read first).** This project was written in an environment that has no Android SDK and no access to Google Maven, Maven Central or the Gradle plugin portal. **The project has not been compiled, and none of the tests have been run yet.** The code is written against the pinned library versions below, and it was checked for consistency with scripts (imports, brackets, string keys and format arguments). Expect a short round of compile fixes on the first build. See *First build* below.

---

## 1. Tech stack

| Area | Choice |
|---|---|
| Language / UI | Kotlin 2.1.0, Jetpack Compose (BOM 2024.12.01, Material 3 1.3) |
| Architecture | Single activity, MVVM, unidirectional data flow with `StateFlow` |
| DI | Hilt 2.54 (KSP) |
| Database | Room 2.6.1 + **SQLCipher 4.6.1** (AES-256 full-database encryption) |
| Preferences | DataStore |
| Navigation | navigation-compose 2.8.5 |
| Serialization | kotlinx.serialization (backup format) |
| Build | AGP 8.7.3, Gradle 8.14.3 wrapper, compileSdk 35, minSdk 26, JDK 17 |
| Exports | PDF (`android.graphics.pdf.PdfDocument`), XLSX (hand-written OOXML, no POI), CSV — no third-party libraries |

## 2. First build

```bash
# Android Studio Ladybug+ or command line with ANDROID_HOME set
./gradlew assembleDebug          # build
./gradlew testDebugUnitTest      # JVM unit tests (calculations, policy, crypto, exports)
./gradlew connectedDebugAndroidTest   # on a device/emulator: Room migration, services, offline checks
```

Notes:
- On the **first** build, Room writes `app/schemas/.../2.json`. `MigrationTest` reads this file. Commit it.
- If any version is unavailable in your mirror, change it in `gradle/libs.versions.toml`. Everything is pinned there.
- `FLAG_SECURE` is set on the activity, so you cannot take screenshots. To capture screens for documentation, temporarily comment it out in `MainActivity`.

## 3. Project structure

```
app/src/main/java/com/smartexpense/pro/
├── core/            Money (paise, Indian grouping, GST maths), DateRanges (presets, FY, buckets)
├── domain/          Enums, Models, TransactionValidator, RecurrenceMath,
│                    Permissions (RolePermissions, ApprovalPolicy), ReportEngine  ← pure Kotlin, unit-tested
├── data/
│   ├── db/          Entities (12 tables), DAOs, TxRow/PaymentRow joins, AppDatabase, MIGRATION_1_2
│   ├── security/    KeyManager (Android Keystore), PinHasher, LockoutPolicy, CryptoBox, AttachmentStore
│   ├── prefs/       SettingsStore (DataStore): business name, widgets, theme, auto-lock
│   └── repo/        SessionManager, AuditLogger, AuthService, MasterRepository,
│                    TransactionService, RecurringService, ReportRepository
├── export/          ReportTable model, CsvExporter, XlsxExporter, PdfExporter
├── backup/          BackupCodec (zip+JSON), BackupManager (encrypted backup/restore)
├── di/              Hilt module (SQLCipher-backed Room)
└── ui/              Theme (M3 tokens), components (charts, inputs, list items), navigation,
                     screens: auth, dashboard, transactions, masters, recurring, reports, admin, settings
```

**Layering rule:** every permission check happens in the **service layer** (`SessionManager.require`, `ApprovalPolicy`). Each DAO query also filters rows in SQL, so a user only gets back rows they are allowed to see. The UI hides controls as a convenience only, so a UI bug cannot get past the checks.

### Database (Room, version 2)
`users, categories (parentId → subcategories), payment_methods, parties, transactions, payments (partial payments), recurring_rules, split_shares, attachments, approvals, audit_logs, budgets`

- All money is stored as `Long` paise. GST rates are stored in basis points (1800 = 18%).
- `MIGRATION_1_2` adds `budgets`. `MigrationTest` builds a real v1 database and migrates it, and Room checks the result against the entities.
- Deleted transactions are soft-deleted first (they go to Trash), and can then be removed permanently.

## 4. Design system (Material 3 tokens)
`ui/theme/` holds the design tokens:
- **Colours:** a palette of deep emerald and saffron, with light and dark schemes. There are also semantic `FinanceColors` (income, expense, pending, plus 8 chart colours) whose text contrast is at least 4.5:1.
- **Type:** an M3 type scale in `sp`, so it follows the system font size. Amounts use tabular figures.
- **Shapes and spacing:** an M3 shape scale and a 4 dp spacing grid (`Spacing`). The minimum touch target is 48 dp.

## 5. Features

### Dashboard and home (20)
1. Greeting header with the user, role, business and date
2. Net balance hero card
3. Total income for the period
4. Total expense for the period
5. Period filters: Today, This week, This month, Last month, Quarter, Financial year (from 1 April), Year, Custom range
6. Change against the previous equal-length period (income, expense, net)
7. Cash in hand (opening balance plus actual cash payments)
8. Bank and UPI balances, plus a per-account breakdown
9. Outstanding payables
10. Outstanding receivables, including money owed to you from split expenses
11. Pending approvals card (shown according to role)
12. Income vs expense trend chart (day, week or month buckets chosen automatically)
13. Spending-by-category donut chart
14. Top 5 categories with share bars
15. Recent transactions
16. Monthly budget progress (overall and per category, with an overspend warning)
17. Recurring entries due in the next 7 days
18. Insights: average daily spend, largest expense, GST input and output, net change
19. Quick actions, plus a floating button to add an expense
20. Customisable widgets: show, hide and reorder 12 cards, saved in DataStore

### Expense management (20)
1. Add expense form with field-level validation
2. Add income
3. Edit, with re-submission for approval when required
4. Soft delete to Trash, with restore and permanent delete
5. Duplicate a transaction
6. Categories: create, edit, delete, and archive when the category is in use, with colours
7. Subcategories, with nesting depth checked
8. Payment methods: Cash, Bank, UPI (ID checked), Card, Wallet and Cheque, each with an opening balance
9. Parties: suppliers, customers and employees, with phone and GSTIN checks
10. GST: 0/5/12/18/28%, inclusive or exclusive, with a live breakdown of taxable value, GST and CGST/SGST
11. Invoice or reference number
12. Partial payments: paid, partial or unpaid when saving; record more payments later; due amount tracked
13. Recurring expenses: daily, weekly, monthly or yearly at any interval, with an optional end date and an option to mark entries as paid automatically. Monthly dates do not drift (31 Jan → 28 Feb → 31 Mar).
14. Split expenses: your share plus other people's shares, split equally (leftover paise handled), each share marked settled when paid
15. Receipt attachments (images and PDFs, up to 10 MB each), encrypted on the device and viewed inside the app
16. Transaction history with full-text search
17. Filters: type, category, payment method, party, approval status, payment status, personal
18. Sorting by date or amount
19. Detail screen showing payments, split shares, receipts and the approval timeline
20. Private personal expenses (see the Security section)

### Reports and analytics (20)
All reports run on Room data through `ReportEngine`. By default only **approved** entries count, and an *Include pending* switch adds pending ones. A scope switch chooses Business, My personal, or both.
1. Daily · 2. Weekly · 3. Monthly · 4. Yearly · 5. Custom-range transaction register
6. Category (expense and income) · 7. Payment mode (by kind and by method)
8. Cash flow (on actual payments, with opening and closing balances) · 9. Bank account report · 10. UPI report
11. Supplier · 12. Customer · 13. Employee
14. GST summary by rate (output, input, net payable or credit carried forward, CGST/SGST split; for information only)
15. Profit and loss (revenue and expense by category, net profit, margin)
16. Period comparison (summary plus category-level comparison)
17. Custom report builder (group by any of 12 dimensions, 6 metrics, filters for category, payment mode, party type and minimum amount)
18. PDF export · 19. Excel (.xlsx) export · 20. CSV export (UTF-8 with BOM so Excel shows Gujarati and Hindi correctly, with protection against formula injection)

### Users, roles and approvals
- Local profiles, each with a PIN. Roles are **Owner, Admin, Manager, Accountant and Employee**.
- The permission matrix is in `RolePermissions` (17 permissions). The Users screen shows it, generated from the same code that enforces it.
- **Approval flow:** Employee and Accountant entries go to **Manager (or Admin)** approval, then to **Owner** final approval. Manager and Admin entries need Owner approval. Owner entries are approved immediately. An Owner's approval is always final. Nobody can approve their own entry, and rejecting an entry requires a reason.
- Only the Owner can create or manage Owners and Admins. The last active Owner cannot be demoted or deactivated.
- The **audit log** records sign-ins, failed sign-ins, every create, update, delete, approval, payment, export, backup and restore, and user change.

### Offline, security, localisation and accessibility
- **Offline by construction:** the manifest requests **no INTERNET or network permission**, so the operating system blocks all sockets for the app. `OfflineTest` checks this on a device. Cloud backup and device-to-device transfer are disabled in `data_extraction_rules.xml`.
- **Encryption at rest:** the database uses SQLCipher AES-256. Its random 32-byte passphrase is wrapped by an AES-GCM key in the Android Keystore. Receipts are encrypted with AES-GCM using the Keystore key.
- **Encrypted backup and restore:** the backup is a `.sepbak` file, encrypted with AES-256-GCM and a key derived from your password with PBKDF2-SHA256 (210,000 iterations). Before restoring, the app decrypts the file and shows what is in it. The restore replaces everything in a single transaction. Receipts are re-encrypted with the new device's key, so a backup can be restored on another phone.
- **Authentication:** PINs are hashed with PBKDF2-HMAC-SHA256 (120,000 iterations) and a per-user salt, and compared in constant time. Simple PINs such as 1111 or 1234 are rejected. After 5 wrong attempts the profile is locked, starting at 1 minute and doubling up to a maximum of 1 hour. The app locks itself after a chosen idle time (1, 2, 5 or 15 minutes; the minimum is 1 minute so the file picker does not sign you out). `FLAG_SECURE` blocks screenshots and hides the app's content in the recent-apps view.
- **Localisation:** English, Hindi and Gujarati, with 450 strings each, generated from a single table so every language has the same keys and format arguments. The language can be changed inside the app (`AppCompatDelegate.setApplicationLocales`, with `locales_config.xml` for Android 13 and later). The first-run screen also has a language picker.
- **Accessibility:** charts and list rows are merged accessibility nodes with spoken summaries. Headings are marked, errors are announced through live regions, switches have state descriptions, touch targets are at least 48 dp, all text sizes follow the system font scale, and all icons have content descriptions.
- **Error handling:** every ViewModel action goes through `launchSafe`, which turns exceptions into localised snackbars. Typed exceptions include permission denied, validation errors, wrong password, invalid backup and storage errors. Database writes that involve files clean up the files if the write fails.

## 6. Tests

| Test | Type | What it checks |
|---|---|---|
| `MoneyAndGstTest` | JVM | Indian grouping, parsing, compact ₹K/L/Cr, GST inclusive and exclusive rounding (taxable + GST = total for every rate) |
| `DateRangesTest` | JVM | Presets, financial year from April, previous period, inclusive end of day, buckets |
| `ReportEngineTest` | JVM | Status and scope filters, summaries, continuous buckets, categories, parties, payment modes, running cash-flow balance, method balances, GST net and split, profit and loss margin, comparisons, budgets, all builder metrics |
| `ValidationAndRecurrenceTest` | JVM | Required fields and ranges, partial payment rules, split sums, equal shares, no month-end drift, intervals and end dates |
| `AccessControlTest` | JVM | Role matrix, role management, two-step approval, no self-approval, Owner approval is final, privacy of personal entries, edit and delete rules |
| `SecurityTest` | JVM | Salted PIN hashes, rejection of simple PINs, lockout steps, backup encryption round trip, wrong password, detection of tampering |
| `ExportTest` | JVM | CSV escaping and formula injection, BOM, XLSX zip structure and well-formed XML, numeric cells |
| `BackupCodecTest` | JVM | Backup round trip with Gujarati text and files, rejection of backups with no Owner |
| `MigrationTest` | Device | Real v1 → v2 migration, checked by Room |
| `CalculationsOnDeviceTest` | Device | Data saved through services: SQL `SUM` matches `ReportEngine`, partial payments, recurring entries created while offline (and created only once) |
| `AccessRestrictionsOnDeviceTest` | Device | Employee → Manager → Owner flow, denied actions for each role, personal entries hidden from the Owner, last Owner protected |
| `OfflineTest` | Device | No network permission is requested, and sockets are blocked |

### Manual offline test
1. Install the debug APK and turn on **Airplane mode** (Wi-Fi and mobile data off).
2. Go through the first-run setup. Add expenses with receipts, record a partial payment, create a recurring entry, and approve an entry as Manager and then as Owner.
3. Export a PDF, Excel and CSV report and open them. Create a backup, clear the app's data, and restore the backup.
4. Switch the language to Gujarati and then Hindi, and repeat a few screens. Turn on TalkBack and check the dashboard charts.

Every step should work exactly as it does online. The app has no network code path.

## 7. Known limitations
- Default categories are created in the language active at setup. On Android 12 and lower, that is the system language, not the language chosen in the app. Categories can be renamed later.
- GST figures are for information only. They assume supply within one state (CGST and SGST). IGST and filing formats such as GSTR-1 are not generated.
- Biometric unlock is not included. PIN is the only sign-in method.
- Recurring entries are created at sign-in, not by a background job. This is deliberate: it keeps the app free of background work and needs no extra permissions.

## 8. Maintaining translations
All UI text lives in `tools/strings_table.py`, one row per key in the format `key|English|Hindi|Gujarati`. After you edit it, regenerate the three `strings.xml` files. The script fails if a key used in the code is missing, or if format arguments (`%1$s`, `%2$d`) differ between languages:

```bash
grep -rhoE "R\.string\.[a-z0-9_]+" app/src/main/java | sort -u | sed 's/R.string.//' > /tmp/keys.txt
python3 tools/gen_strings.py app/src/main/res /tmp/keys.txt
```

## 9. Get the APK without installing Android Studio
1. Create a free GitHub repository and upload this whole folder, including the hidden `.github` folder.
2. Open the repository's **Actions** tab. The **Build APK** workflow starts automatically, or press **Run workflow**.
3. When it finishes (about 5–10 minutes), open the run and download **SmartExpensePro-debug-apk**. Unzip it to get `app-debug.apk`.
4. Copy the APK to your Android phone (Android 8 or newer), open it, and allow "Install unknown apps" when asked.

If the build fails, open the failed step and copy the red error lines. Those are the compile errors to fix.
