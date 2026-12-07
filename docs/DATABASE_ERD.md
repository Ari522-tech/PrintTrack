# PrintTrack Database Design & ERD

## Entity-Relationship Diagram

One `staff_requester` in `USERS` can submit zero or many `PRINT_REQUESTS`, and each `PRINT_REQUESTS` row belongs to exactly one `USERS` requester (`1..1` on the requester side, `0..*` on the print request side).

```mermaid
erDiagram
    USERS {
        INT user_id PK "Auto-increment primary key"
        VARCHAR(100) full_name "Staff or operator display name"
        VARCHAR(50) username UK "Unique login username"
        VARCHAR(255) password_hash "Bcrypt password hash"
        ENUM role "staff_requester | print_operator"
    }

    PRINT_REQUESTS {
        INT request_id PK "Auto-increment primary key"
        INT requester_id FK "Required reference to USERS.user_id"
        VARCHAR(255) document_title "Title of document to print"
        INT page_count "Positive page count"
        INT copies "Positive copy count"
        ENUM print_mode "black_and_white | color"
        VARCHAR(255) file_path "Required relative path to uploaded PDF"
        ENUM status "pending | in_progress | ready"
        DATETIME created_at "Submission timestamp"
        DATETIME deleted_at "NULL until cancelled (soft delete)"
    }

    USERS ||--o{ PRINT_REQUESTS : "submits"
```

## Relationships & Cardinalities

- **Relationship**: `USERS (1) ----< (0..*) PRINT_REQUESTS`
- **Foreign Key**: `print_requests.requester_id` references `users.user_id`.
- **Referential Integrity**: `ON DELETE RESTRICT ON UPDATE CASCADE`
  - Hard deletes and cascading deletes are strictly prohibited.
  - Cancelling a print request sets `deleted_at = NOW()` on `print_requests` while preserving the database row, uploaded PDF file on disk, and `requester_id` foreign-key relationship.
  - Active job queries filter `WHERE deleted_at IS NULL`.
  - Cancelled history queries filter `WHERE deleted_at IS NOT NULL` and present the job status as `Cancelled`.

## Preconfigured Accounts

Exactly two accounts are seeded in `backend/sql/schema.sql`:

| Role | Username | Full Name | Password (for verification) |
| :--- | :--- | :--- | :--- |
| `staff_requester` | `staff1` | Campus Staff | `StaffPass123!` |
| `print_operator` | `operator1` | Print Operator | `OperatorPass123!` |
