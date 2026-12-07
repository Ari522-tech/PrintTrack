# PrintTrack PHP & MySQL API

## Directory Layout

- `sql/schema.sql`: MySQL schema (`users`, `print_requests`) and the 2 preconfigured seed accounts (`staff1`, `operator1`).
- `config/config.php`: Database connection constants and HMAC token secret.
- `includes/db.php`: PDO MySQL connector.
- `includes/auth.php`: Bearer token signing/verification, role checks, and JSON response helpers.
- `includes/request_helpers.php`: Input validation, PDF magic-byte/MIME validation, status transitions, and JSON formatters.
- `api/*.php`: JSON & multipart endpoints (`login`, `activate_account`, `list_requests`, `get_request`, `submit_request`, `edit_request`, `cancel_request`, `update_status`, `download_pdf`, `register_staff`).
- `uploads/`: Protected directory storing uploaded PDFs (`uploads/.htaccess` blocks direct unauthenticated access).

## Deploying to AwardSpace (or any PHP 8+ / MySQL host)

1. **Create MySQL Database**:
   - Log in to AwardSpace Control Panel -> **MySQL Databases** -> Create a database and note the host (e.g. `fdb1030.awardspace.net`), database name, username, and password.
2. **Import Schema & Seed Accounts**:
   - Open **phpMyAdmin** for the new database and import `backend/sql/schema.sql`.
   - Verify `users` contains exactly 2 accounts:
     - `staff1` (`staff_requester`, password `StaffPass123!`)
     - `operator1` (`print_operator`, password `OperatorPass123!`)
3. **Configure PHP Backend**:
   - Edit `backend/config/config.php` with your AwardSpace MySQL host, database name, user, password, and a new random `API_SECRET`.
4. **Upload via File Manager / FTP**:
   - Upload the contents of `backend/` into your domain/subdomain web root (e.g., `your-subdomain.atwebpages.com/api/` -> ensure `backend/api/`, `backend/config/`, `backend/includes/`, `backend/uploads/`, and `backend/.htaccess` keep their relative folder structure).
   - Ensure `uploads/` is writable (`0755` or `0775`) by PHP.
   - Enable free SSL/HTTPS on your AwardSpace domain/subdomain if available, or configure the hosted domain URL in `app/build.gradle.kts` (`API_BASE_URL`). Do **not** use `localhost` or an IP address.

## Verification Checklist (Task 4)

1. **Valid login (both roles)**:
   - `POST /api/login.php` with `staff1` / `StaffPass123!` -> HTTP 200, `role: "staff_requester"`, returns `token`.
   - `POST /api/login.php` with `operator1` / `OperatorPass123!` -> HTTP 200, `role: "print_operator"`, returns `token`.
2. **Invalid credentials rejected**:
   - `POST /api/login.php` with wrong password -> HTTP 401.
3. **Requester cannot mark a job Ready (Role Enforcement)**:
   - `POST /api/update_status.php` with `staff1` token and `{"request_id": 1, "status": "ready"}` -> HTTP 403 (`Forbidden: this action requires the print_operator role.`).
4. **Valid status sequence enforced**:
   - `POST /api/update_status.php` with `operator1` token skipping `pending` -> `ready` -> HTTP 409.
   - `pending` -> `in_progress` -> `ready` -> HTTP 200.
5. **Ownership & passwordless registration enforced**:
   - `operator1` registers a second `staff_requester` via `register_staff.php` without setting a password and receives a one-time `setup_code`; the new requester sets their own private password via `activate_account.php` on first sign-in.
   - Another `staff_requester` cannot edit, cancel, view, or download another requester's job -> HTTP 403.
6. **Input limits & soft-delete cancellation enforced**:
   - `page_count` is validated in `1..600`, `copies` in `1..500`, and PDFs up to `15 MB`.
   - `POST /api/cancel_request.php` sets `deleted_at = NOW()`, keeps row + `uploads/*.pdf` + `requester_id`, excludes it from `?view=active`, and returns it in `?view=cancelled` with `display_status: "cancelled"`.
