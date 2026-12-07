# PrintTrack — Campus Print Centre Job Tracker

PrintTrack is a Java/XML Android application backed by a PHP & MySQL REST API for managing campus printing requests. Staff requesters upload PDFs and track job progress from their phone, while the print operator processes the queue, opens uploaded PDFs, updates job statuses, views cancelled history, and registers new staff accounts.

---

## Roles & Permitted Actions

| Role | Permitted Actions |
| :--- | :--- |
| **Staff Requester** (`staff_requester`) | Submit a print request with a PDF (`pending`), preview documents, track live status, receive Ready notifications, and edit or soft-cancel their own `pending` jobs. |
| **Print Operator** (`print_operator`) | View all active jobs with requester names, search & filter the queue, open uploaded PDFs, advance jobs in order (`pending` → `in_progress` → `ready`), view cancelled jobs in a separate history list, and register new staff requester accounts (using a one-time setup code so the operator never knows the requester's password). |

Both roles sign in from the same `LoginActivity` and land on the same role-aware `DashboardActivity`, which displays only the actions permitted for the signed-in role.

---

## Preconfigured Accounts

Seeded in [backend/sql/schema.sql](backend/sql/schema.sql):

| Role | Username | Full Name | Password |
| :--- | :--- | :--- | :--- |
| `staff_requester` | `staff1` | Campus Staff | `StaffPass123!` |
| `print_operator` | `operator1` | Print Operator | `OperatorPass123!` |

---

## Database Design & Soft-Delete Policy

Full ERD and data dictionary: [docs/DATABASE_ERD.md](docs/DATABASE_ERD.md)

- **One-to-Many (`1 : N`)**: `users (1) ──< (0..*) print_requests` via `print_requests.requester_id` → `users.user_id`.
- **Foreign Key Integrity**: `ON DELETE RESTRICT ON UPDATE CASCADE` (hard deletes and cascading deletes are prohibited).
- **Soft-Delete Cancellation**: Cancelling a `pending` job sets `deleted_at = NOW()` in MySQL while retaining the row, uploaded PDF file, and `requester_id` relationship. Active queries filter `deleted_at IS NULL`; history queries filter `deleted_at IS NOT NULL` and display the status as `Cancelled`.

---

## Android App Features

- **Role-Based Dashboard & Navigation**: Single login ([LoginActivity.java](app/src/main/java/com/example/printtrack/ui/LoginActivity.java)) → shared dashboard ([DashboardActivity.java](app/src/main/java/com/example/printtrack/ui/DashboardActivity.java)) → [JobListActivity.java](app/src/main/java/com/example/printtrack/ui/JobListActivity.java), [JobStatusActivity.java](app/src/main/java/com/example/printtrack/ui/JobStatusActivity.java), [RequestFormActivity.java](app/src/main/java/com/example/printtrack/ui/RequestFormActivity.java), [RegisterStaffActivity.java](app/src/main/java/com/example/printtrack/ui/RegisterStaffActivity.java), [ActivateAccountActivity.java](app/src/main/java/com/example/printtrack/ui/ActivateAccountActivity.java), and [PdfViewerActivity.java](app/src/main/java/com/example/printtrack/ui/PdfViewerActivity.java).
- **PDF Picker, Auto Page Count & Validation**:
  - Uses `ActivityResultContracts.OpenDocument` (`application/pdf`, max 15 MB, `%PDF-` header check).
  - Automatically counts pages using `PdfRenderer` and locks the `Page Count` field for non-password-protected PDFs (falling back to manual entry if encrypted).
  - Enforces `page_count` (`1..600`) and `copies` (`1..500`) on both Android and PHP.
- **In-App PDF Preview & Viewer**:
  - Preview before submitting/editing in `RequestFormActivity` and view uploaded PDFs in `JobStatusActivity`.
  - Continuous vertical scrolling (`RecyclerView` + `LruCache`), pinch-to-zoom (`1.0x–3.5x`), double-tap zoom, page indicator, and external viewer fallback via `FileProvider`.
- **Queue Search, Filters & Pull-to-Refresh**:
  - Search by document title or requester name, Deep Teal status filter chips (`All`, `Pending`, `In Progress`, `Ready`), and `SwipeRefreshLayout`.
- **Passwordless Staff Registration & First-Time Activation**:
  - Operator enters only Full Name and Username; the server generates an 8-character one-time setup code (`XXXX-XXXX`).
  - Signing in with the setup code automatically opens `ActivateAccountActivity` so the staff member sets their own private password.
- **Notifications**:
  - Foreground 10-second polling ([PrintTrackApp.java](app/src/main/java/com/example/printtrack/PrintTrackApp.java)) while open + periodic `WorkManager` background polling ([JobNotificationWorker.java](app/src/main/java/com/example/printtrack/notifications/JobNotificationWorker.java)) notify requesters when a job moves to `Ready` (or `In Progress`) and notify the operator of new `Pending` requests.
- **UI & Branding**:
  - Material 3 light theme with Deep Teal (`#174B50`), Accent Teal (`#299A91`), Cool White (`#F4F7F7`), elevated White cards (`#FFFFFF`), Dark Charcoal text, consistent status badges, and custom PrintTrack adaptive/legacy launcher icons.

---

## Hosted API Endpoints

Configured in [app/build.gradle.kts](app/build.gradle.kts) (`API_BASE_URL = "http://printtrack.atwebpages.com/api/"`) with domain-specific cleartext rules in [network_security_config.xml](app/src/main/res/xml/network_security_config.xml):

| Endpoint | Method | Role | Purpose |
| :--- | :--- | :--- | :--- |
| `api/login.php` | `POST` | Public | Sign in with username/password (or one-time setup code) |
| `api/activate_account.php` | `POST` | Public | Set private password on first login with setup code |
| `api/list_requests.php?view=active\|cancelled` | `GET` | Both | List active or cancelled requests scoped by role |
| `api/get_request.php?request_id=...` | `GET` | Both | Fetch single job details (ownership enforced) |
| `api/submit_request.php` | `POST` | `staff_requester` | Multipart PDF upload & job creation (`pending`) |
| `api/edit_request.php` | `POST` | `staff_requester` | Edit own active `pending` job (optional PDF replace) |
| `api/cancel_request.php` | `POST` | `staff_requester` | Soft-cancel own `pending` job (`deleted_at = NOW()`) |
| `api/update_status.php` | `POST` | `print_operator` | Advance job `pending` → `in_progress` → `ready` |
| `api/download_pdf.php?request_id=...` | `GET` | Operator / Owner | Stream protected PDF through authenticated API |
| `api/register_staff.php` | `POST` | `print_operator` | Register `staff_requester` with one-time setup code |

---

## Project Structure

```text
PrintTrack/
├── app/
│   └── src/
│       ├── main/
│       │   ├── java/com/example/printtrack/
│       │   │   ├── PrintTrackApp.java
│       │   │   ├── config/ApiConfig.java
│       │   │   ├── data/SessionManager.java
│       │   │   ├── model/{PrintRequest,User}.java
│       │   │   ├── network/{ApiResponse,PrintTrackApiClient}.java
│       │   │   ├── notifications/{JobNotificationHelper,JobNotificationScheduler,JobNotificationWorker}.java
│       │   │   ├── ui/{LoginActivity,ActivateAccountActivity,DashboardActivity,JobListActivity,JobStatusActivity,RequestFormActivity,RegisterStaffActivity,PdfViewerActivity,PrintRequestAdapter,PdfPageAdapter,PinchZoomLayout}.java
│       │   │   └── util/{ActivityUiHelper,PdfFileUtils,PrintRequestFilter,RequestValidator,StatusBadgeHelper}.java
│       │   └── res/ ...
│       └── test/java/com/example/printtrack/{ExampleUnitTest,PrintTrackUnitTest}.java
├── backend/
│   ├── .htaccess
│   ├── README.md
│   ├── api/*.php
│   ├── config/{config.php,config.example.php}
│   ├── includes/{auth.php,db.php,request_helpers.php}
│   ├── sql/schema.sql
│   ├── tests/verify_api_rules.php
│   └── uploads/{.htaccess,.gitkeep}
└── docs/DATABASE_ERD.md
```

---

## Deployment & Verification

### Deploy Backend to AwardSpace
See [backend/README.md](backend/README.md) for full steps:
1. Import [backend/sql/schema.sql](backend/sql/schema.sql) into your AwardSpace MySQL database via phpMyAdmin.
2. Update `DB_HOST`, `DB_NAME`, `DB_USER`, `DB_PASS`, and `API_SECRET` in [backend/config/config.php](backend/config/config.php).
3. Upload `backend/.htaccess`, `backend/api/`, `backend/config/`, `backend/includes/`, and `backend/uploads/` (with `755` permissions on `uploads/`) to your subdomain root.

### Run Local Verification
- **PHP API rule & schema checks**:
  ```powershell
  php backend/tests/verify_api_rules.php
  ```
- **Android unit tests & APK build**:
  ```powershell
  ./gradlew :app:testDebugUnitTest :app:assembleDebug
  ```
