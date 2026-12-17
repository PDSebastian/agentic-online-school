# online-school

Școală online: cursuri, profesori, înscrieri pe locuri limitate. Planul: `online-school-docs/PLAN.md`; contractul: `openapi.yaml` (codul se potrivește contractului, nu invers).

## Stack și porturi
- Java 21, Spring Boot 4.1.2, MySQL 8.4, Flyway, springdoc 3.2.1 (`online-school-api/pom.xml`).
- Porturi: api `8090`, MySQL `3307`, nginx de la pasul O `8190`, ai `8083`, client `5175` (Playwright `5176`), pgvector `5434`.
- Compose și `.env.example` în `online-school-ops`; `.env` nu se comite, secretele doar din variabile de mediu.

## Comenzi (din `online-school-api`)
- `mvn`, nu `mvnw`: `mvn clean compile`, `mvn test` (unit), `mvn verify` (cu `*IT`).
- Integrarea rulează pe MySQL din Testcontainers (`TestcontainersConfiguration`).

## Cod
- Pachet de bază `ro.mycode.onlineschool`; un pachet per feature (`courses`, `teachers`, `enrollments`) cu `model`, `repository`, `dto`, `exceptions`, `mapper`, `service`, `controller` (model: `dba80c1`, `7d8ddc7`).
- `<X>CommandService` și `<X>QueryService`, interfață + `Impl`; DTO-uri `record` `<X>Request` / `<X>Response`; mapper static; id `Long`; `@RequiredArgsConstructor`.
- `<X>NotFoundException` / `<X>AlreadyExistsException` extind `NotFoundException` / `ConflictException` din `system/exceptions`; handler comun `system/GlobalExceptionHandler`.
- Rute `/api/...`; `POST` 201 cu `Location`, `delete` 204. Fără comentarii în cod, doar Arrange / Act / Assert în teste.
- Erori `ProblemDetail`, mesaje în engleză: 400 (cu `errors` pe câmp), 401, 403, 404, 409, 500 cu `Unexpected server error`, fără mesajul excepției.

## Date
- Schema doar prin Flyway, `ddl-auto: validate`; `V<n>__descriere.sql`, numerotate ca în `STRUCTURA_BD.md`; o migrare aplicată nu se editează, se adaugă alta.
- Coloană obligatorie pe tabel cu rânduri: nulabilă → completare → `NOT NULL`; pornești API-ul pe baza de dezvoltare, nu doar `mvn verify`.

## Acces și teste
- Conturile stau în Keycloak (API-ul nu are login, nici parole); roluri `STUDENT`, `TEACHER`, `ADMIN`; permisiuni deduse din rol, în cod, fără moștenire.
- Trei niveluri: unit, `@WebMvcTest`, integrare `*IT`; de la F3a cu token real, fără `@WithMockUser`.

## Git
- Commit-uri în engleză, Conventional Commits cu feature-ul ca scope (`feat(courses): add courses migration, entity and repository`), un pas = un commit. Comunicarea în română.
