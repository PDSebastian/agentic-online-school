# online-school — structura bazei de date

MySQL 8.4, `utf8mb4`, schema doar prin Flyway. Banii: `DECIMAL(10,2)`.

| Migrare | Ce face | Feature |
|---|---|---|
| `V1__create_courses.sql` | `courses` | F1 |
| `V2__create_users.sql` | `users` | F3a |
| `V3__create_teachers.sql` | `teachers` + `courses.teacher_id` | F2 |
| `V4__add_teacher_account.sql` | `teachers.account_id` | F3b |
| `V5__create_enrollments.sql` | `enrollments` | F4 |
| `V6__seed_catalog.sql` | 4 profesori, 12 cursuri | F4 |

Conturile stau în API, în `users` (de la F3a); parola doar ca hash BCrypt.

## `users`

| Coloană | Tip | Reguli |
|---|---|---|
| `id` | `BIGINT` | PK, auto increment; `sub` din token |
| `email` | `VARCHAR(255)` | NOT NULL, UNIQUE, salvat cu litere mici |
| `password_hash` | `VARCHAR(100)` | NOT NULL, BCrypt |
| `full_name` | `VARCHAR(120)` | NOT NULL |
| `role` | `VARCHAR(20)` | NOT NULL (`STUDENT`, `TEACHER`, `ADMIN`) |
| `created_at` | `DATETIME(6)` | NOT NULL |

## `courses`

| Coloană | Tip | Reguli |
|---|---|---|
| `id` | `BIGINT` | PK, auto increment |
| `title` | `VARCHAR(120)` | NOT NULL, UNIQUE |
| `description` | `TEXT` | |
| `price` | `DECIMAL(10,2)` | NOT NULL |
| `capacity` | `INT` | NOT NULL |
| `created_at` | `DATETIME(6)` | NOT NULL |
| `teacher_id` | `BIGINT` | NOT NULL, FK → `teachers.id` (din V3) |

## `teachers`

| Coloană | Tip | Reguli |
|---|---|---|
| `id` | `BIGINT` | PK, auto increment |
| `full_name` | `VARCHAR(120)` | NOT NULL |
| `email` | `VARCHAR(160)` | NOT NULL, UNIQUE |
| `account_id` | `BIGINT` | NULL, UNIQUE, FK → `users.id`; `sub` din token, scris la prima cerere a profesorului pe o rută care are nevoie de fișă (din V4) |

## `enrollments`

| Coloană | Tip | Reguli |
|---|---|---|
| `id` | `BIGINT` | PK, auto increment |
| `student_id` | `BIGINT` | NOT NULL, FK → `users.id` (`sub` din token) |
| `student_email` | `VARCHAR(160)` | NOT NULL, emailul din token la înscriere |
| `student_name` | `VARCHAR(120)` | NOT NULL, numele din token la înscriere |
| `course_id` | `BIGINT` | NOT NULL, FK → `courses.id` |
| `status` | `VARCHAR(20)` | NOT NULL (`ACTIVE`, `COMPLETED`, `CANCELLED`) |
| `price_paid` | `DECIMAL(10,2)` | NOT NULL |
| `created_at` | `DATETIME(6)` | NOT NULL |

Același cursant poate avea mai multe înscrieri la același curs (una anulată, apoi una nouă), deci perechea (`student_id`, `course_id`) nu e unică în bază; regula „o singură înscriere `ACTIVE`” se verifică în serviciu.

`teachers.account_id` rămâne gol până la prima cerere a profesorului pe o rută care are nevoie de fișă (`/users/me` nu leagă); emailul din fișă e folosit o singură dată, ca să găsească fișa.
