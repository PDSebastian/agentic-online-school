# online-school — contractul API

Contractul dintre `online-school-api`, `online-school-ai` și `online-school-client`. JSON peste tot, erori ca `ProblemDetail`. Forma completă a API-ului: `openapi.yaml`.

## Adresa de bază

| Etapă | API | AI (`/api/assistant/`, `/mcp`) |
|---|---|---|
| până la O (api din IDE) | `http://localhost:8090` | `http://localhost:8083` |
| de la O (nginx, intrare unică) | `http://localhost:8190` | `http://localhost:8190` |

De la O, nginx rutează: `/api/assistant/` și `/mcp` → `online-school-ai`, `/api/` → `online-school-api`; `/actuator/` → 404. Căile rămân cele de mai jos, nginx nu taie prefixe. Clientul își citește adresele din `config.json`.

## Erori

```json
{"status": 409, "title": "Conflict", "detail": "Course with title 'X' already exists"}
```

La 400 de validare apare și `errors`: `{"title": "must not be blank"}`.

| Cod | Când |
|---|---|
| 400 | corp sau parametri invalizi |
| 401 | rută protejată fără token sau cu token invalid / expirat; login greșit (pe rutele publice un token invalid se ignoră) |
| 403 | token valid, fără permisiunea cerută |
| 404 | resursa nu există (sau nu e a ta) |
| 409 | regulă de business încălcată |
| 500 | eroare neașteptată: `ProblemDetail` cu `detail` fix `Unexpected server error`, fără mesajul excepției; cauza se vede în logul serviciului |

## Autentificare

Conturile stau în API, în tabela `users` (de la F3a). Tokenul îl emite API-ul la login și se trimite în `Authorization: Bearer <token>`.

| Cine | Cum apare contul | Rol |
|---|---|---|
| cursant | se înregistrează singur, `POST /api/auth/register` cu `"role":"STUDENT"` | `STUDENT` |
| profesor | se înregistrează singur, cu `"role":"TEACHER"` și același email ca fișa `Teacher` | `TEACHER` |
| administrator | creat la pornirea API-ului din `ADMIN_EMAIL` / `ADMIN_PASSWORD`, dacă emailul nu există; prin înregistrare → 400 | `ADMIN` |

| Rută | Acces | Corp | Răspuns |
|---|---|---|---|
| `POST /api/auth/register` | public | `RegisterRequest` | 201 `UserResponse` / 400 / 409 |
| `POST /api/auth/login` | public | `LoginRequest` | 200 `TokenResponse` / 400 / 401 |
| `GET /api/users/me` | autentificat | — | 200 `UserResponse` / 401 |

```
RegisterRequest {email, password (min. 8), fullName, role: STUDENT | TEACHER}
LoginRequest    {email, password}
TokenResponse   {accessToken, tokenType: "Bearer", expiresIn: 900}
UserResponse    {id, email, fullName, roles: [string], authorities: [string]}
```

- `id` este id-ul din `users` (același cu `sub` din token); `roles` = `["<rolul contului>"]`, `authorities` = permisiunile rolului.
- Email folosit (fără diferență de majuscule) → 409 `Email '…' is already registered`. Email inexistent și parolă greșită → același 401, `Invalid email or password`.
- Tokenul: HS256, semnat cu `JWT_SECRET`, valabil 15 minute. Claim-uri: `sub` (id-ul contului), `email`, `name`, `role`, `permissions`. Permisiunile se deduc din rol la login și se citesc din `permissions` la fiecare cerere.

```bash
curl -s -X POST http://localhost:8090/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"<email>","password":"<parola>"}' | jq -r .accessToken
```

| Rol | Permisiuni |
|---|---|
| `STUDENT` | `ENROLLMENT_CREATE`, `ENROLLMENT_READ_OWN` |
| `TEACHER` | `COURSE_WRITE_OWN`, `ENROLLMENT_READ_TEACHING`, `ENROLLMENT_COMPLETE_TEACHING` |
| `ADMIN` | `COURSE_WRITE`, `TEACHER_WRITE`, `ENROLLMENT_READ_ALL` |

Secțiunile despre `online-school-ai` și MCP sunt încă scrise pe Keycloak; se adaptează la conturile din API când ajungi la ele (F5, F6).

Rolurile nu se moștenesc: adminul nu se înscrie la cursuri, profesorul nu are permisiunile adminului. Profesorul din token e legat de fișa lui `Teacher` pe `sub`, la prima cerere a profesorului pe o rută care are nevoie de fișă (`PUT /api/courses/{id}`, `GET /api/teaching/courses`), nu la `GET /api/users/me`; legarea e după email (comparație fără diferență de majuscule), o singură dată. Un `TEACHER` fără fișă nu are cursuri ale lui.

## Rută → permisiune → roluri

| Rută | Permisiune | Roluri |
|---|---|---|
| `POST /api/auth/register`, `POST /api/auth/login` | public | oricine |
| `GET /api/users/me` | autentificat | `STUDENT`, `TEACHER`, `ADMIN` |
| `GET /api/teachers`, `GET /api/teachers/{id}` | public | oricine |
| `GET /api/courses`, `GET /api/courses/{id}` | public | oricine |
| `POST /api/teachers`, `PUT /api/teachers/{id}`, `DELETE /api/teachers/{id}` | `TEACHER_WRITE` | `ADMIN` |
| `POST /api/courses`, `DELETE /api/courses/{id}` | `COURSE_WRITE` | `ADMIN` |
| `PUT /api/courses/{id}` | `COURSE_WRITE`, sau `COURSE_WRITE_OWN` pe cursul tău | `ADMIN`; `TEACHER` |
| `GET /api/teaching/courses` | `COURSE_WRITE_OWN` | `TEACHER` |
| `POST /api/enrollments`, `PATCH /api/enrollments/{id}/cancel` | `ENROLLMENT_CREATE` | `STUDENT` |
| `GET /api/enrollments`, `GET /api/enrollments/{id}` | `ENROLLMENT_READ_OWN` | `STUDENT` |
| `GET /api/teaching/enrollments` | `ENROLLMENT_READ_TEACHING` | `TEACHER` |
| `PATCH /api/teaching/enrollments/{id}/complete` | `ENROLLMENT_COMPLETE_TEACHING` | `TEACHER` |
| `GET /api/admin/enrollments` | `ENROLLMENT_READ_ALL` | `ADMIN` |
| `GET /actuator/health/**` | public | oricine (nerutat de nginx) |
| `GET /swagger-ui/**`, `GET /v3/api-docs/**` | public în proiectele de exersat (protejat doar în model); după O nginx rutează doar `/api/`, deci Swagger rămâne pe portul API-ului (8090) | oricine |
| `POST /api/assistant/index` (`ai`) | `COURSE_WRITE` | `ADMIN` |
| `POST /api/assistant/ask` (`ai`) | autentificat | `STUDENT`, `TEACHER`, `ADMIN` |
| `POST /mcp` (`ai`) | token cu scope `mcp`; fiecare unealtă cere rolul ei | vezi „MCP: autorizare” |

## Profesori

| Rută | Acces | Corp | Răspuns |
|---|---|---|---|
| `GET /api/teachers` | public | — | 200 `[TeacherResponse]`, sortați după nume |
| `GET /api/teachers/{id}` | public | — | 200 / 404 |
| `POST /api/teachers` | `TEACHER_WRITE` | `{fullName, email}` | 201 + `Location` / 400 / 409 email duplicat |
| `PUT /api/teachers/{id}` | `TEACHER_WRITE` | `{fullName, email}` | 200 / 400 / 404 / 409 |
| `DELETE /api/teachers/{id}` | `TEACHER_WRITE` | — | 204 / 404 / 409 dacă are cursuri |

```
TeacherResponse  {id, fullName, email}
```

## Cursuri

| Rută | Acces | Corp | Răspuns |
|---|---|---|---|
| `GET /api/courses` | public | — | 200 `PageResponse<CourseResponse>` / 400 |
| `GET /api/courses/{id}` | public | — | 200 / 404 |
| `POST /api/courses` | `COURSE_WRITE` | `CourseRequest` | 201 + `Location` / 400 / 404 profesor / 409 titlu duplicat |
| `PUT /api/courses/{id}` | `COURSE_WRITE`, sau `COURSE_WRITE_OWN` pe cursul tău | `CourseRequest` | 200 / 400 / 404 (și pentru un curs inexistent, înaintea lui 403) / 409 / 403 dacă nu e cursul tău sau schimbi `teacherId` |
| `DELETE /api/courses/{id}` | `COURSE_WRITE` | — | 204 / 404 / 409 dacă are înscrieri |
| `GET /api/teaching/courses` | `COURSE_WRITE_OWN` | — | 200 `PageResponse<CourseResponse>` la cursurile tale (aceiași parametri, fără `teacherId`: dacă îl trimiți, e ignorat); pagină goală dacă nu ai fișă / 400 |

Parametri la listă: `teacherId`, `search` (în titlu, fără diferență de majuscule), `page` (implicit 0), `size` (implicit 12, maximum 50), `sort` (`title`, `price`, `createdAt`; implicit `title`), `direction` (`asc` / `desc`; implicit `asc`).

```
CourseRequest    {title, description, price, capacity, teacherId}
CourseResponse   {id, title, description, price, capacity, availableSeats, createdAt, teacher: TeacherResponse}
PageResponse<T>  {content: [T], page, size, totalElements, totalPages}
```

`availableSeats` = `capacity` − înscrierile `ACTIVE`.

## Înscrieri

| Rută | Acces | Corp | Răspuns |
|---|---|---|---|
| `POST /api/enrollments` | `ENROLLMENT_CREATE` | `{courseId}` | 201 + `Location` `EnrollmentResponse` / 400 / 404 curs / 409 curs plin / 409 deja înscris |
| `GET /api/enrollments` | `ENROLLMENT_READ_OWN` | — | 200 `[EnrollmentResponse]`, cele mai noi primele |
| `GET /api/enrollments/{id}` | `ENROLLMENT_READ_OWN` | — | 200 / 404 dacă nu e a ta |
| `PATCH /api/enrollments/{id}/cancel` | `ENROLLMENT_CREATE` | — | 200 / 404 dacă nu e a ta / 409 dacă nu e `ACTIVE` |
| `GET /api/teaching/enrollments` | `ENROLLMENT_READ_TEACHING` | — | 200 `PageResponse<EnrollmentResponse>` la cursurile tale (`page`, `size`, `courseId`, `status`) / 400 |
| `PATCH /api/teaching/enrollments/{id}/complete` | `ENROLLMENT_COMPLETE_TEACHING` | — | 200 / 404 dacă nu e la un curs al tău / 409 dacă nu e `ACTIVE` |
| `GET /api/admin/enrollments` | `ENROLLMENT_READ_ALL` | — | 200 `PageResponse<EnrollmentResponse>` (`page`, `size`, `status`) / 400 |

```
EnrollmentResponse  {id, status, pricePaid, createdAt, studentEmail, studentName, courseId, courseTitle}
```

Stări: `ACTIVE → COMPLETED`, `ACTIVE → CANCELLED`. Orice altă tranziție → 409. Anularea eliberează locul.

## Asistent (`online-school-ai`)

| Rută | Acces | Corp | Răspuns |
|---|---|---|---|
| `POST /api/assistant/ask` | autentificat (același token) | `{question}` | 200 `{answer, sources: [{title, excerpt}]}` / 400 / 503 fără `ANTHROPIC_API_KEY` |
| `POST /api/assistant/index` | `COURSE_WRITE` | — | 200 `{documents, chunks}` |

Serverul MCP: `POST /mcp` (Streamable HTTP), vezi „MCP: autorizare”.

## MCP: autorizare

`/mcp` primește doar tokenuri din realm cu audiența `online-school-mcp`, adică cerute cu scope-ul `mcp` (îl poate cere `online-school-cli`; un token obișnuit are `aud: account` și e refuzat cu 401). Fiecare unealtă cere o permisiune proprie, care este un rol de client al `online-school-mcp`; rolurile apar în token la `resource_access.online-school-mcp.roles`, iar `online-school-ai` le transformă în autorități `MCP_<rol>`.

| Unealtă | Permisiune (rol de client) | Autoritate | Implicit | Cheamă în API |
|---|---|---|---|---|
| `search_courses` | `courses.search` | `MCP_courses.search` | `STUDENT`, `TEACHER`, `ADMIN` | `GET /api/courses` (`search`, `teacherId`, `page`, `size`) |
| `get_course` | `courses.read` | `MCP_courses.read` | `STUDENT`, `TEACHER`, `ADMIN` | `GET /api/courses/{id}` |
| `list_teachers` | `teachers.list` | `MCP_teachers.list` | `STUDENT`, `TEACHER`, `ADMIN` | `GET /api/teachers` |
| `list_my_enrollments` | `enrollments.list-own` | `MCP_enrollments.list-own` | doar `STUDENT` | `GET /api/enrollments` |
| `get_enrollment` | `enrollments.read-own` | `MCP_enrollments.read-own` | doar `STUDENT` | `GET /api/enrollments/{id}` |
| `list_teaching_enrollments` | `teaching.read` | `MCP_teaching.read` | doar `TEACHER` | `GET /api/teaching/enrollments` (`courseId`, `status`, `page`, `size`) |

`STUDENT`, `TEACHER` și `ADMIN` sunt roluri compuse peste aceste roluri de client; nu se schimbă cod ca să dai sau să iei o unealtă, ci rolurile din consola Keycloak (Realm roles → rolul → Associated roles → clientul `online-school-mcp`; sau Users → Role mapping). Schimbarea se vede la tokenul următor (15 minute).

Comportament:

- fără token sau cu token fără audiența `online-school-mcp`: 401, cu `WWW-Authenticate: Bearer`;
- `tools/list` arată doar uneltele permise: `STUDENT` 5, `TEACHER` 4, `ADMIN` 3;
- unealtă chemată fără permisiune (inclusiv una ascunsă din listă): rezultat MCP cu `isError: true` și textul `Access denied: missing permission <rol>`, nu o listă goală;
- argumentele necunoscute sunt refuzate, nu ignorate: `search_courses {"query":"java"}` → `isError: true` cu un mesaj care numește argumentul (parametrul corect e `search`);
- uneltele trimit mai departe tokenul apelantului către `api`, care aplică regulile lui: un cursant își vede doar înscrierile lui, un profesor doar pe ale cursurilor lui. Tokenul cu scope-ul `mcp` e acceptat și de `api`;
- erorile de protocol (sesiune lipsă 400, sesiune necunoscută 404) sunt obiecte JSON-RPC `{code, message}`, fără stack trace.
