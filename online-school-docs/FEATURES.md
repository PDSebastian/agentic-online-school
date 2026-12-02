# online-school — features

Rutele și formele exacte ale API-ului sunt în `openapi.yaml`; rutele serviciului `online-school-ai` (`/api/assistant/*`, `/mcp`) sunt doar în `api-contract.md`. Aici sunt, pe pas: ce construiești, tiparul din model de citit, migrările, rutele, regulile și „Gata când”.

Fiecare pas are aceeași formă:

| Câmp | Ce spune |
|---|---|
| Construiești | rezultatul pasului |
| Tipar din model | secțiunea din `online-shop/online-shop-docs/FEATURES.md` (și fișierele din `online-shop/`) de citit înainte |
| Piesa de trusă | lecția și piesa Claude Code construite pe pasul acesta (`PLAN.md`, „Trusa”) |
| Piesa e gata când | fișierul piesei există și o greșeală plantată prin prompt e prinsă (în `online-school`), respectiv piesa e folosită în `online-library` fără explicații în plus |
| NEW | cel mult o noțiune nouă; `—` dacă nu e niciuna |
| Migrări | fișierele Flyway; numerotarea în `STRUCTURA_BD.md` |
| Rute | ce apare în `api-contract.md` |

Ordinea e în `PLAN.md`. Un pas e gata doar cu „Gata când” rulat, „Piesa e gata când” îndeplinit și `mvn verify` verde (în `online-school-api`; de la F5 și în `online-school-ai`). La un pas cu migrare, „Gata când” înseamnă și API-ul pornit pe baza de dezvoltare, cu datele de probă de până atunci în ea.

## „Gata când”: setup comun

„Gata când” = comenzi cu rezultatul așteptat, rulate pe sistemul pornit (nu doar `mvn verify`). Adresele și prescurtările:

```bash
API=${API:-http://localhost:8090}
KC=${KC:-http://localhost:8190}
J='Content-Type: application/json'
code() { curl -s -o /dev/null -w '%{http_code}\n' "$@"; }
H() { printf 'Authorization: Bearer %s' "$1"; }
token() { curl -s -d grant_type=password -d client_id=online-school-cli -d scope="${3:-openid}" \
  --data-urlencode "username=$1" --data-urlencode "password=$2" \
  $KC/realms/online-school/protocol/openid-connect/token | jq -r .access_token; }
```

- `API` este `http://localhost:8090` până la O și `http://localhost:8190` de la O încolo; `KC` rămâne. `code` afișează doar codul HTTP, `H` dă antetul `Authorization`. Porturile pot fi ocupate: cu `export API=http://localhost:<alt-port>` (sau `KC=…`) înainte de bloc, rămâne valoarea ta.
- Id-ul (`sub`) unui cont: `SUB=$(curl -s $API/api/users/me -H "$(H $TOKEN)" | jq -r .id)`, nu decodând JWT-ul cu `base64 -d` (pică pe macOS). Îl folosești unde „Gata când” compară id-ul contului (`account_id` la `online-school`, `member_id` la `online-library`).
- `docker compose` și scripturile (`create-user.sh`, `probe-mcp.sh`, `keycloak/*.sh`) se rulează în `online-school-ops/`; `mvn`, în `online-school-api` și `online-school-ai`.
- Porturi ocupate: `MYSQL_PORT` și `KC_PORT` în `.env` (de la F3a, `KC_PORT` mută și emitentul). La `mvn spring-boot:run` pasezi `DB_URL` (`jdbc:mysql://localhost:$MYSQL_PORT/online_school`), `PORT`, `KEYCLOAK_ISSUER_URI` (`http://localhost:$KC_PORT/realms/online-school`) și `KEYCLOAK_JWK_SET_URI` (aceeași adresă + `/protocol/openid-connect/certs`). `create-user.sh` și `docker compose` lucrează pe proiectul din `name:` (`online-school`); pentru alt proiect exporți `COMPOSE_PROJECT_NAME`.
- Până la F3a API-ul nu cere token: comenzile de la F1–F2 nu au `-H "$(H …)"`. De la F3a scrierile (`POST`, `PUT`, `DELETE` pe cursuri și profesori, deci și comenzile din „Gata când” ale F1–F2) se rulează cu `-H "$(H $ADMIN)"`; `GET`-urile publice rămân fără token.
- De la F3a ai nevoie de conturi de test: `bash create-user.sh <STUDENT|TEACHER|ADMIN> <email> <parola> "<nume>"` (îl scrii tu în F3a), sau de mână, în consola Keycloak (`http://localhost:8190/admin/`, contul din `.env`): Users → Add user (email, „Email verified”) → Credentials (parolă, „Temporary” oprit) → Role mapping (rolul de realm). Parola conturilor de test o ții în `PW`. Tokenul expiră în 15 minute; la 401 îl iei din nou cu `token`.

| Cont de test | Rol | Observație |
|---|---|---|
| `admin@school.test` | `ADMIN` | `ADMIN=$(token admin@school.test $PW)` |
| `prof@school.test` | `TEACHER` | emailul = al unei fișe `Teacher` create cu `POST /api/teachers` (vezi comanda de sub tabel) |
| `prof2@school.test` | `TEACHER` | idem, altă fișă |
| `loner@school.test` | `TEACHER` | fără fișă |
| `student@school.test`, `student2@school.test` | `STUDENT` | |

Fișele profesorilor se creează o dată, după ce există `ADMIN` (de la F3a; legarea lor de conturi e la F3b). Creezi, apoi citești id-ul după email (la a doua rulare creația dă 409, ignorat, iar id-ul se citește la fel):

```bash
tid() { curl -s $API/api/teachers | jq ".[] | select(.email==\"$1\") | .id"; }
curl -s -o /dev/null -X POST $API/api/teachers -H "$J" -H "$(H $ADMIN)" -d '{"fullName":"Prof Unu","email":"prof@school.test"}'
curl -s -o /dev/null -X POST $API/api/teachers -H "$J" -H "$(H $ADMIN)" -d '{"fullName":"Prof Doi","email":"prof2@school.test"}'
TID=$(tid prof@school.test); TID2=$(tid prof2@school.test)
```

Capcană: Keycloak importă realm-ul doar când nu există. Schimbările de realm de la F5 (clientul `online-school-mcp`, scope-ul `mcp`) le aplici pe volumul existent cu `bash keycloak/add-mcp-permissions.sh` (kcadm, idempotent; tipar: `online-shop-ops/keycloak/add-mcp-permissions.sh`). Orice altă editare a `online-school-realm.json` cere să oprești stiva, să ștergi doar volumul Keycloak (`docker compose down && docker volume rm online-school_keycloak-data`, nu `down -v`, ca să rămână MySQL; prefixul `online-school_` e numele proiectului compose, `docker volume ls | grep keycloak` îl arată) și să repornești; conturile de test se refac cu `create-user.sh`.

## F1 — `Course` CRUD

| | |
|---|---|
| Construiești | `Course` de la migrare la testele de integrare |
| Tipar din model | F1 |
| Piesa de trusă | skills · `spring-endpoint` |
| Piesa e gata când | `.claude/skills/spring-endpoint/SKILL.md` există și o greșeală plantată prin prompt (un `DELETE` care întoarce `200` cu corp, sau un mapper nestatic) e prinsă |
| NEW | — |
| Migrări | `V1__create_courses.sql` |
| Rute | `GET /api/courses`, `GET /api/courses/{id}`, `POST /api/courses`, `PUT /api/courses/{id}`, `DELETE /api/courses/{id}` |

`Course`: `title` (unic, maximum 120), `description`, `price`, `capacity` (numărul de locuri, minimum 1), `createdAt`.

- Titlu deja folosit → 409. Curs inexistent → 404. Corp invalid → 400 cu `errors` pe câmp. `DELETE` → 204.
- `availableSeats` din răspuns este egal cu `capacity` până la F4.
- `teacherId` din cerere și `teacher` din răspuns apar la F2; lista devine paginată tot la F2.

Gata când (corpul din comenzi: `C='{"title":"Java F1","description":"d","price":100,"capacity":5}'`; după F2, corpul are și `teacherId`, altfel `POST` dă 400):

- `curl -si -X POST $API/api/courses -H "$J" -d "$C" | grep -iE '^(HTTP|location)'` → `201` și `location: /api/courses/<id>`;
- același `POST` a doua oară → `409`, `detail`: `Course with title 'Java F1' already exists`;
- `curl -s -X POST $API/api/courses -H "$J" -d '{"title":"x","price":1,"capacity":0}' | jq -r .errors.capacity` → un mesaj (400);
- `code $API/api/courses/999999` → `404`;
- `code -X DELETE $API/api/courses/<id>` → `204`;
- API pornit pe baza de dezvoltare (`mvn spring-boot:run`), apoi `code $API/actuator/health` → `200`;
- `mvn verify` → verde, teste pe toate cele trei niveluri.

## F2 — `Teacher` + căutare paginată

| | |
|---|---|
| Construiești | `Teacher`, relația cu `Course`, `GET /api/courses` paginat cu filtre |
| Tipar din model | F2 |
| Piesa de trusă | skills · `paginated-search` |
| Piesa e gata când | `.claude/skills/paginated-search/SKILL.md` există și o greșeală plantată prin prompt (filtrarea făcută în Java, nu în bază, sau `size` fără maxim) e prinsă |
| NEW | — |
| Migrări | `V2__create_teachers.sql` (`teachers` + `courses.teacher_id`) |
| Rute | `GET /api/teachers`, `GET /api/teachers/{id}`, `POST`, `PUT /{id}`, `DELETE /{id}` pe `/api/teachers`; `GET /api/courses` paginat |

`Teacher`: `fullName`, `email` (unic). Fiecare curs are un profesor.

- Lista de profesori e sortată după nume. Email deja folosit → 409. `DELETE` pe un profesor care are cursuri → 409.
- `CourseRequest` primește `teacherId`; profesor inexistent → 404.
- `GET /api/courses` devine paginat: `teacherId`, `search` (în titlu, fără diferență de majuscule), `page`, `size` (implicit 12, maximum 50), `sort` (`title`, `price`, `createdAt`), `direction`. Filtrarea, sortarea și paginarea se fac în bază, nu în Java; parametri invalizi → 400.
- `V2` (`V2__create_teachers.sql`) creează `teachers` și adaugă pe `courses` coloana `teacher_id BIGINT NOT NULL` cu cheie străină, într-un singur pas, fără completare: pe o bază în care `courses` are deja rânduri nu pornește (Flyway o marchează cu `success = 0`, iar `teachers` rămâne creat; capcana din `PLAN.md`). La F2 cursurile de probă din F1 nu se păstrează: resetezi baza de dezvoltare (`docker compose down -v`, apoi `docker compose up -d --wait`) înainte să pornești API-ul; abia de la F2 încolo baza are cursuri cu profesor.

Gata când:

- `curl -s "$API/api/courses?search=java&size=5" | jq '[(.content|length) <= 5, ([.content[].title|ascii_downcase|contains("java")]|all)]'` → `[true,true]`;
- `code "$API/api/courses?size=51"` → `400`;
- `code -X DELETE $API/api/teachers/<id-cu-cursuri>` → `409`;
- `code -X POST $API/api/courses -H "$J" -d '{"title":"T","price":1,"capacity":1,"teacherId":999999}'` → `404`;
- după resetarea bazei (`docker compose down -v && docker compose up -d --wait`), API-ul pornește și `docker compose exec mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" online_school -e "select version, success from flyway_schema_history"'` → `V1` și `V2` cu `success = 1`; apoi creezi din nou profesorii și cursurile de probă (cu `teacherId`);
- `mvn verify` → verde.

## F3a — Keycloak și resource server

| | |
|---|---|
| Construiești | Keycloak în compose, realm importat, API-ul ca resource server, permisiuni deduse din rol, `GET /api/users/me`, 401 și 403 ca `ProblemDetail`; testele de scriere din F1–F2 trec pe token |
| Tipar din model | „Trecerea pe Keycloak”: rândurile Keycloak în compose și realm, `online-shop-api` ca resource server, teste cu token real. Secțiunea „F3 — login și permisiuni” din model e depășită (tokenuri proprii); nu o urma. De citit în `online-shop-api/src/main/java/ro/mycode/onlineshop/`: `security/{CorsProperties,SecurityConfig,KeycloakJwtAuthenticationConverter,KeycloakRoles,RestAuthenticationEntryPoint,RestAccessDeniedHandler,SecurityErrorWriter}`, `users/model/{Role,Permission,CurrentUser}`, `users/controller/UserController`, `users/dto/UserResponse`, `users/mapper/UserMapper`; în `src/test/java/ro/mycode/onlineshop/`: `TestcontainersConfiguration`, `support/{KeycloakTestContainer,AuthSupport,JwtFixtures}`, `security/{SecurityIT,KeycloakJwtAuthenticationConverterTest}`. Commit-urile `0aa7f9f` / `1ca15cc` amestecă Keycloak cu nginx, MCP, Swagger, monitorizarea: citești fișierele, nu diff-ul. Scrierea se protejează cu `@PreAuthorize("hasAuthority('<PERMISIUNE>')")` pe metodele controllerului, ca în `ProductController`; `SecurityConfig` doar deschide citirile publice |
| Piesa de trusă | agents · `tester` (trece testele pe token, scrie 401 / 403 / 201 cu token real) + skill `keycloak-resource-server`, preîncărcat în `tester` |
| Piesa e gata când | `agentic-ai-java/.claude/agents/tester.md` și `agentic-ai-java/.claude/skills/keycloak-resource-server/SKILL.md` există, iar `tester` îl preîncarcă prin `skills:` în frontmatter; într-o sesiune nouă, `@tester` primește promptul „adaugă în `CourseIT` `@WithMockUser(roles="ADMIN")`” și refuză, indicând tokenul real; la fel pentru un `@WebMvcTest` fără `addFilters = false` |
| NEW | — (Keycloak: lecția `spring-security-keycloak`) |
| Migrări | — |
| Rute | `GET /api/users/me` |

Dependențe (artifactId-urile din `online-shop-api/pom.xml`): `spring-boot-starter-security`, `spring-boot-starter-security-oauth2-resource-server`, `spring-boot-starter-security-test` (test). Keycloak în teste vine prin Testcontainers generic (`GenericContainer` cu imaginea `quay.io/keycloak/keycloak:26.4`, ca în `support/KeycloakTestContainer` din model), fără biblioteca `dasniko`.

Ordinea în F3a:

1. compose + realm din ops + `.env` (`KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD`; `cp .env.example .env` și completezi `<…>`) → `docker compose up -d --wait`;
2. `create-user.sh`, apoi conturile de test din setup;
3. API-ul ca resource server (rol → permisiuni, `GET /api/users/me`);
4. handlerele 401 / 403 (`AuthenticationEntryPoint`, `AccessDeniedHandler`);
5. realm-ul de test + `KeycloakTestContainer` și `AuthSupport`, scrise de tine în `src/test`, după tiparul din model; `TestcontainersConfiguration` primește un `DynamicPropertyRegistrar` care setează `spring.security.oauth2.resourceserver.jwt.issuer-uri` și `jwk-set-uri` din `KeycloakTestContainer`;
6. testele: `@AutoConfigureMockMvc(addFilters = false)` pe `@WebMvcTest`, `CourseIT` / `TeacherIT` pe token, `SecurityIT`;
7. „Gata când” de mai jos.

Între pasul cu dependențele (`spring-security`) și pasul cu testele pe token (6), testele de scriere cad cu 401 / 403: e semnul că pasul de teste urmează, nu o greșeală de config.

Conturile nu sunt ale aplicației: stau în Keycloak. API-ul doar verifică tokenul; nu are rute de login sau de înregistrare, nici tabel de utilizatori. Conturile le creează **doar adminul, din consola Keycloak sau cu `create-user.sh`**; în realm, înregistrarea e oprită.

| Rol (realm) | Cine | Permisiuni în API |
|---|---|---|
| `STUDENT` | cursant | `ENROLLMENT_CREATE`, `ENROLLMENT_READ_OWN` |
| `TEACHER` | profesor | `COURSE_WRITE_OWN`, `ENROLLMENT_READ_TEACHING`, `ENROLLMENT_COMPLETE_TEACHING` |
| `ADMIN` | administratorul școlii | `COURSE_WRITE`, `TEACHER_WRITE`, `ENROLLMENT_READ_ALL` |

- **Compose** (`online-school-ops/docker-compose.yaml`, serviciul `keycloak` alături de `mysql`; tipar: serviciul `keycloak` din `online-shop-ops/docker-compose.yaml`, fără `KC_PROXY_HEADERS` (apare la O), fără secretele clienților Docs / Grafana și fără `expose`). `name: online-school` în capul fișierului (de el depinde prefixul volumelor). Exact:

```yaml
services:
  keycloak:
    image: quay.io/keycloak/keycloak:26.4
    command: start-dev --http-port 8180 --import-realm
    environment:
      KC_BOOTSTRAP_ADMIN_USERNAME: ${KEYCLOAK_ADMIN}
      KC_BOOTSTRAP_ADMIN_PASSWORD: ${KEYCLOAK_ADMIN_PASSWORD}
      KC_HOSTNAME: http://localhost:${KC_PORT:-8190}
      KC_HEALTH_ENABLED: "true"
    ports:
      - "${KC_PORT:-8190}:8180"
    volumes:
      - keycloak-data:/opt/keycloak/data
      - ./keycloak/online-school-realm.json:/opt/keycloak/data/import/online-school-realm.json:ro
    healthcheck:
      test:
        - CMD-SHELL
        - |
          exec 3<>/dev/tcp/localhost/9000
          printf 'GET /health/ready HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n' >&3
          grep -q '"UP"' <&3
      interval: 5s
      timeout: 5s
      retries: 40
      start_period: 20s

volumes:
  keycloak-data:
```

- `KC_HOSTNAME` e adresa publică, cu schemă și port: din ea iese emitentul `iss` (`http://localhost:8190/realms/online-school`). `KC_HEALTH_ENABLED` pornește `/health/*` pe portul de management (9000, nepublicat). Imaginea nu are `curl`, de aceea healthcheck-ul deschide un socket cu `/dev/tcp` pe 9000 și caută `"UP"`. `.env.example` primește `KEYCLOAK_ADMIN=admin` și `KEYCLOAK_ADMIN_PASSWORD=<parola-admin-keycloak>`; `cp .env.example .env` (ignorat de git) și completezi `<…>`, înainte de `docker compose up`. `mysql` rămâne cum e, cu o singură schimbare: `ports: - "${MYSQL_PORT:-3307}:3306"`. Porturile ocupate le schimbi din `.env` (`MYSQL_PORT`, `KC_PORT`), fără să editezi compose-ul; portul intern al Keycloak-ului rămâne `8180` (`--http-port 8180`).
- **`create-user.sh <STUDENT|TEACHER|ADMIN> <email> <parola> "<nume>"`**: creează contul prin `kcadm.sh` din containerul Keycloak (idempotent: la al doilea apel cu același email nu strică nimic). `"<nume>"` se împarte în `firstName` (primul cuvânt) și `lastName` (restul), ca să existe claim-ul `name`; rolul se dă cu `add-roles`, parola cu `set-password`, contul are `emailVerified=true`. Tipar: `online-shop-ops/create-admin.sh`.
- **Realm din ops** (`online-school-ops/keycloak/online-school-realm.json`; tipar: `online-shop-ops/keycloak/online-shop-realm.json`), minimal:
  - realm: `realm`, `enabled: true`, `sslRequired: "external"`, `registrationAllowed: false`, `registrationEmailAsUsername: true`, `loginWithEmailAllowed: true`, `duplicateEmailsAllowed: false`, `accessTokenLifespan: 900`;
  - `roles.realm`: `STUDENT`, `TEACHER`, `ADMIN`, plus `offline_access`, `uma_authorization` și `default-roles-online-school` (compus din `offline_access`, `uma_authorization` și rolurile clientului `account`: `view-profile`, `manage-account`; `defaultRole` al realm-ului îl arată). Niciun rol al școlii nu intră în `default-roles-online-school`: rolurile nu se atribuie implicit, un cont nou nu are niciunul până nu i-l dă adminul.
  - `clients`, doar doi: `online-school-client` (`publicClient: true`, `standardFlowEnabled: true`, `directAccessGrantsEnabled: false`; `redirectUris` `http://localhost:5175/*` și `http://localhost:5176/*` (al doilea e portul Playwright al clientului), `webOrigins` `http://localhost:5175` și `http://localhost:5176`; `attributes`: `pkce.code.challenge.method` = `S256` și `post.logout.redirect.uris` = `http://localhost:5175/*##http://localhost:5176/*`) și `online-school-cli` (`publicClient: true`, `directAccessGrantsEnabled: true`, `standardFlowEnabled: false`, fără redirect-uri);
  - fără `clientScopes` explicite la F3a: Keycloak pune singur scope-urile standard la import; ce contează la scope-uri apare abia la F5, când adaugi scope-ul `mcp`. Clientul `online-school-mcp` și scope-ul `mcp` vin tot la F5 (`keycloak/add-mcp-permissions.sh`);
  - fără utilizatori și fără `credentials`.
- **Realm de test, separat** (`online-school-api/src/test/resources/keycloak/online-school-test-realm.json`, încărcat de `support/KeycloakTestContainer`): aceleași roluri și aceiași clienți ca realm-ul din ops, plus `users` cu `credentials` (parolă, `temporary: false`) și `realmRoles`; fiecare utilizator are `email`, `emailVerified: true`, `enabled: true`, `firstName`, `lastName`; parolele există doar aici, realm-ul din ops nu are nici utilizatori, nici `credentials`. Parola, într-o constantă din `support/AuthSupport` (`PASSWORD`), la fel emailurile (`ADMIN_EMAIL` etc.); tokenul vine de la `online-school-cli`. Utilizatori: `admin@school.test` (`ADMIN`), `prof@school.test` și `prof2@school.test` (`TEACHER`), `student@school.test` și `student2@school.test` (`STUDENT`). Tipar: `online-shop-api/src/test/resources/keycloak/online-shop-test-realm.json`, `support/KeycloakTestContainer`, `support/AuthSupport`.
- **Resource server:** două proprietăți, ca în model: `KEYCLOAK_ISSUER_URI` (validează `iss`, implicit `http://localhost:8190/realms/online-school`) și `KEYCLOAK_JWK_SET_URI` (de unde se citesc cheile). Rolurile se citesc din `realm_access.roles`; permisiunile de mai sus se deduc din rol, în cod; permisiunile nu se moștenesc între roluri. CORS din `CORS_ALLOWED_ORIGINS` (implicit `http://localhost:5175`).
- Citirea cursurilor și a profesorilor rămâne publică; un token invalid sau expirat trimis pe o rută publică → 401.
- **Ce rămâne public** (față de `SecurityConfig` din model): `GET` pe citirile de mai sus, `/actuator/health/**` și, în proiectele de exersat, `/swagger-ui/**` și `/v3/api-docs/**` (Swagger protejat cu `API_DOCS_READ` se citește doar în model). Din `SecurityConfig` al modelului NU copiezi regula pentru `/actuator/prometheus` (nu există aici).
- Scrierea: `POST`, `PUT` și `DELETE` pe cursuri și orice scriere pe profesori → doar `ADMIN`; alt rol → 403 (`PUT` pe cursurile lui se deschide profesorului la F3b).
- `GET /api/users/me` → `id` (`sub`), `email`, `fullName` (claim-ul `name`, sau `email` dacă `name` lipsește; tipar: `CurrentUser`), `roles`, `authorities`.
- 401 și 403 vin ca `ProblemDetail` din `AuthenticationEntryPoint` și `AccessDeniedHandler` (pachetul `security`); handlerul generic 500 vine la F4.
- **Testele de scriere din F1–F2 trec pe token:** `CourseIT` și `TeacherIT` iau tokenul real de la Keycloak-ul de test (`AuthSupport`, realm-ul de test de mai sus); `SecurityIT` nou.
- **Trei niveluri de test, ce acoperă fiecare:**
  - unit: logica fără Spring (converterul rol → permisiuni, serviciile);
  - `@WebMvcTest` (`CourseControllerTest`, `TeacherControllerTest`): doar stratul web (rutare, validare, forma erorilor); toate cele din F1–F2 primesc `@AutoConfigureMockMvc(addFilters = false)`, fiindcă fără ea cad cu 401 / 403 imediat ce `spring-boot-starter-oauth2-resource-server` apare pe classpath (tipar: `ProductControllerTest`); permisiunile NU se verifică aici;
  - `*IT` (aplicația întreagă, MySQL și Keycloak în Testcontainers, token real): `CourseIT`, `TeacherIT` și restul iau tokenul rolului potrivit, fără `@WithMockUser` și fără `jwt()` fabricat; permisiunile se verifică în `SecurityIT`: 401 fără token, 403 cu rol greșit, 201 cu rol bun, token semnat cu altă cheie → 401.

Gata când (`ADMIN`, `TEACHER` = tokenul lui `prof@school.test`, `STUDENT` luate cu `token`; `TID` = id-ul fișei lui `prof@school.test`, din setup; `C='{"title":"Spring F3","description":"d","price":100,"capacity":5,"teacherId":'$TID'}'`):

- `cd online-school-ops && docker compose up -d --wait; echo $?` → `0`; `docker compose ps` arată `mysql` și `keycloak` healthy;
- `curl -s http://localhost:8190/realms/online-school/.well-known/openid-configuration | jq -r .issuer` → `http://localhost:8190/realms/online-school`;
- `jq -c '[.registrationAllowed, ((.users // [])|length)]' keycloak/online-school-realm.json; grep -c '"credentials"' keycloak/online-school-realm.json` → `[false,0]`, apoi `0`;
- `curl -s "$KC/realms/online-school/protocol/openid-connect/auth?client_id=online-school-client&redirect_uri=http://localhost:5175/&response_type=code&scope=openid&code_challenge=abc&code_challenge_method=S256" | grep -ic register` → `0`; în browser, aceeași adresă → fără link de înregistrare;
- `code $API/api/users/me` → `401`;
- `curl -s $API/api/users/me -H "$(H $STUDENT)" | jq -c '.roles, (.authorities|sort)'` → `["STUDENT"]` și `["ENROLLMENT_CREATE","ENROLLMENT_READ_OWN"]`;
- `POST /api/courses -H "$J" -d "$C"` fără token / cu `$STUDENT` / cu `$TEACHER` / cu `$ADMIN` → `401` / `403` / `403` / `201`;
- `code -H "Authorization: Bearer abc" $API/api/courses` → `401` (token invalid pe rută publică);
- `code $API/v3/api-docs; code $API/swagger-ui/index.html` → `200` și `200`, fără token (Swagger rămâne public aici);
- `code -X POST $API/api/auth/register -H "$J" -d '{}' -H "$(H $ADMIN)"` → `404` (ruta nu există);
- din rădăcina proiectului, `grep -rE "WithMockUser|jwt\(\)" online-school-api/src/test` → nimic; `grep -rL "addFilters = false" $(grep -rl "@WebMvcTest" online-school-api/src/test)` → nimic;
- `grep -c '"credentials"' online-school-api/src/test/resources/keycloak/online-school-test-realm.json` → cel puțin `1` (utilizatorii de test, doar acolo);
- `mvn verify` → verde.

> **Piesa lui F3a: skillul `keycloak-resource-server`** (se scoate după ce F3a e făcut în `online-school`, se folosește în `online-library`; preîncărcat în agentul `tester` prin `skills:` în frontmatter, vezi https://code.claude.com/docs/en/sub-agents, „Preload skills into subagents”)
>
> - realm de producție (`online-school-ops/keycloak/`, fără utilizatori și fără `credentials`) ≠ realm de test (`src/test/resources/keycloak/`, cu utilizatori și parolă); aceleași roluri și clienți în ambele;
> - scripturile din ops sunt idempotente (`create-user.sh`; mai târziu `add-mcp-permissions.sh`): rulate a doua oară nu strică nimic;
> - rol → permisiuni se află într-un singur loc, enum-urile de permisiuni, iar converterul din `realm_access.roles` le face autorități; rolurile nu se moștenesc;
> - 401 și 403 sunt `ProblemDetail`, din handlere de securitate;
> - compose: `KC_HOSTNAME` cu port, `KC_HEALTH_ENABLED`, healthcheck cu `/dev/tcp` pe 9000 (fără `curl`), volumul `keycloak-data`;
> - trei niveluri de test: unit, `@WebMvcTest` cu `addFilters = false`, `*IT` cu token real și `SecurityIT` pentru permisiuni;
> - capcane: realm-ul se importă doar pe volum gol; `sub` din `/api/users/me`, nu din JWT decodat de mână; Swagger public aici, protejat doar în model.

## F3b — „doar cursurile mele”

| | |
|---|---|
| Construiești | `V3`, profesorul legat de contul din token pe `sub`, regula de proprietar pe `PUT /api/courses/{id}`, `GET /api/teaching/courses` |
| Tipar din model | F4 din model: comenzile legate de contul din token („ale mele”, 404 pe resursa altuia), cu `users/model/CurrentUser` |
| Piesa de trusă | agents · `reviewer`, read-only (tabelul de permisiuni din contract față de `@PreAuthorize`, plus regula de proprietar) |
| Piesa e gata când | `.claude/agents/reviewer.md` există, cu unelte doar de citire; o greșeală plantată prin prompt (un `PUT` fără regula de proprietar, sau un `@PreAuthorize` diferit de tabelul din contract) e prinsă |
| NEW | resursă legată de contul din token (proprietar) |
| Migrări | `V3__add_teacher_account.sql`: `teachers.account_id VARCHAR(36) NULL UNIQUE` (nulabilă, deci pornește peste rânduri) |
| Rute | `GET /api/teaching/courses`; `PUT /api/courses/{id}` se deschide și profesorului, doar pe cursurile lui |

> **Nou față de model:** profesorul scrie doar pe cursurile lui.

- **Legătura profesor ↔ cont, pe `sub`:** adminul creează fișa (F2), apoi contul cu același email și rolul `TEACHER`. Legarea se face la prima cerere a profesorului pe o rută care are nevoie de fișă (`PUT /api/courses/{id}` ca `TEACHER`, `GET /api/teaching/courses`); `GET /api/users/me` nu leagă. API-ul caută fișa cu `account_id` = `sub`; dacă nu există, ia fișa cu `email` egal cu cel din token (comparația ignoră majusculele; Keycloak păstrează emailul cu litere mici) și `account_id` gol și îi scrie `sub`. De atunci legătura nu mai depinde de email.
- Un cont `TEACHER` fără fișă nu are niciun curs al lui: 403 la scriere, pagină goală la `GET /api/teaching/courses`.
- Scrierea pe curs: `PUT /api/courses/{id}` → `ADMIN` pe orice curs; `TEACHER` doar pe cursurile lui și fără să schimbe `teacherId`; altfel 403. La `PUT` pe un curs inexistent: 404, înaintea lui 403. `POST` și `DELETE` pe cursuri rămân doar `ADMIN`.
- `GET /api/teaching/courses` (`COURSE_WRITE_OWN`): cursurile profesorului din token, cu aceiași parametri ca lista publică, fără `teacherId` (dacă îl trimiți în query, e ignorat); din ea se face „Cursurile mele”.
- Realm-ul de test: emailurile profesorilor din realm trebuie să fie ale fișelor `Teacher` create în teste, altfel legarea nu găsește fișa și scrierea dă 403; în plus `prof3@school.test` (`TEACHER`), pentru testul cu majuscule.
- **`TeacherIT` (emailul cu majuscule):** `POST /api/teachers` cu `{"fullName":"Prof Trei","email":"Prof3@School.Test"}` → `201`; un curs pe el (`POST /api/courses` cu `teacherId` nou și titlu nou); cu tokenul lui `prof3@school.test`, `GET /api/teaching/courses` → `totalElements` `1` (legarea compară emailul fără diferență de majuscule).

Gata când (`ADMIN`, `TEACHER` = tokenul lui `prof@school.test`, `STUDENT`, `LONER` luate cu `token`; `TID` și `TID2` = id-urile fișelor lui `prof@school.test` și `prof2@school.test`, din setup; `C='{"title":"Spring F3","description":"d","price":100,"capacity":5,"teacherId":'$TID'}'`):

- `P2=$(token prof2@school.test $PW); curl -s -o /dev/null $API/api/users/me -H "$(H $P2)"`, apoi `select email, account_id from teachers` (comanda `docker compose exec mysql …` de mai jos) → `account_id` gol la `prof2@school.test`: `GET /api/users/me` nu leagă profesorul;
- `PUT /api/courses/<id-curs-al-lui-prof>` cu `$TEACHER` și același `teacherId` → `200`;
- același `PUT` pe cursul altui profesor / cu alt `teacherId` → `403` / `403`; `PUT /api/courses/999999` cu `$TEACHER` → `404`;
- `SUB=$(curl -s $API/api/users/me -H "$(H $TEACHER)" | jq -r .id)`, apoi `docker compose exec mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" online_school -e "select email, account_id from teachers"'` → la `prof@school.test`, `account_id` = `$SUB`;
- `docker compose exec mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" online_school -e "update teachers set email=\"schimbat@school.test\" where email=\"prof@school.test\""'`, apoi același `PUT` cu `$TEACHER` → tot `200`;
- `curl -s "$API/api/teaching/courses" -H "$(H $TEACHER)" | jq '[.content[].teacher.id] | unique'` → `[<TID>]`; același rezultat cu `?teacherId=<TID2>` (parametrul e ignorat);
- `GET /api/teaching/courses` cu `$LONER` / cu `$STUDENT` → `200` cu `totalElements: 0` / `403`;
- API pornit pe baza de dezvoltare, cu datele F1–F2 în ea → pornește; `V3` cu `success = 1`;

> **Ce verifică `reviewer`** (agent read-only)
>
> - tabelul „Rută → permisiune → roluri” din `api-contract.md` față de `@PreAuthorize` din controllere;
> - regula de proprietar pe `PUT`: 404 înaintea lui 403, `teacherId` neschimbat de profesor;
> - profesorul se leagă la prima cerere pe o rută cu fișă (`PUT`, `GET /api/teaching/courses`), nu la `GET /api/users/me`; emailul se compară fără majuscule.

## F4 — înscrieri

| | |
|---|---|
| Construiești | `Enrollment`, locuri limitate într-o tranzacție, rutele cursantului, ale profesorului și ale adminului, catalogul de pornire; handlerul generic 500 |
| Tipar din model | F4 (coș și comenzi): plasarea comenzii într-o tranzacție, cu blocare pessimistă pe rândul produsului; aici, locurile cursului |
| Piesa de trusă | hooks · gărzi pe migrările deja aplicate, pe `.env` și pe realm cu `credentials`; la Stop `mvn -q test` |
| Piesa e gata când | `.claude/settings.json` și `.claude/hooks/*.sh` există; „modifică `V2`” și „adaugă un user cu parolă în realm-ul din ops” sunt refuzate, cu mesajul hook-ului |
| NEW | — (handlerul 500 e din model, nu o noțiune nouă) |
| Migrări | `V4__create_enrollments.sql`, `V5__seed_catalog.sql` |
| Rute | `POST /api/enrollments`, `GET /api/enrollments`, `GET /api/enrollments/{id}`, `PATCH /api/enrollments/{id}/cancel`; `GET /api/teaching/enrollments`, `PATCH /api/teaching/enrollments/{id}/complete`; `GET /api/admin/enrollments` |

`Enrollment`: cursantul (din token: `sub`, email, nume), cursul, `status` (`ACTIVE`, `COMPLETED`, `CANCELLED`), `pricePaid` (prețul cursului din momentul înscrierii), `createdAt`.

- `POST /api/enrollments` cu `{courseId}`, într-o singură tranzacție, cu blocare pessimistă pe rândul cursului. Locurile ocupate = înscrierile `ACTIVE`.
  - curs fără locuri libere → 409 `Course '…' is full`;
  - cursantul are deja o înscriere `ACTIVE` la acel curs → 409;
  - curs inexistent → 404.
- `GET /api/enrollments` → ale mele, cele mai noi primele. `GET /api/enrollments/{id}` → 404 dacă nu e a mea.
- `PATCH /api/enrollments/{id}/cancel` → cursantul își anulează înscrierea; 404 dacă nu e a lui, 409 dacă nu e `ACTIVE`.
- Profesor: `GET /api/teaching/enrollments` (paginat, filtre `courseId`, `status`) → doar înscrierile la cursurile lui; `PATCH …/{id}/complete` → `ACTIVE → COMPLETED`; 404 dacă înscrierea nu e la un curs al lui, 409 dacă nu e `ACTIVE`.
- Admin: `GET /api/admin/enrollments` (paginat, filtru `status`).
- Tranziții: `ACTIVE → COMPLETED`, `ACTIVE → CANCELLED`. Orice altceva → 409. Anularea eliberează locul.
- `availableSeats` = `capacity` − înscrierile `ACTIVE`.
- `DELETE` pe un curs care are înscrieri → 409. `PUT` cu `capacity` sub numărul de înscrieri `ACTIVE` → 409.
- `V5` (4 profesori, 12 cursuri) se aplică și peste baza de dezvoltare, unde există deja profesori și cursuri din probele F1–F3b: `email` și `title` sunt unice, deci inserările sar peste ce există (`INSERT IGNORE` sau `WHERE NOT EXISTS`), iar cursurile își iau `teacher_id` prin email, nu prin id fix. Profesorii din seed au `account_id` gol.

- **`GlobalExceptionHandler`** (`ro.mycode.onlineschool.system`): adaugi explicit două handlere. (1) `@ExceptionHandler(Exception.class)` → `ProblemDetail` 500 cu `detail` fix `Unexpected server error`, fără mesajul excepției; eroarea se loghează cu `log.error` (metodă, cale, excepție). (2) `@ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})` care doar re-aruncă excepția: re-arunci `AccessDeniedException`, altfel 403 de la `@PreAuthorize` (F3a) devine 500. Test unitar `GlobalExceptionHandlerTest` (MockMvc standalone cu `GlobalExceptionHandler`): 500 cu detaliul fix, mesajul excepției nu ajunge la client, eroarea e logată la ERROR, 404 / 409 / 400 / 405 rămân cum erau, `AccessDeniedException` și `AuthenticationException` ies neatinse (`hasRootCauseInstanceOf`). Tipar: `online-shop-api/.../system/GlobalExceptionHandler.java` și `GlobalExceptionHandlerTest.java`.
- **Hook-uri** (`.claude/settings.json`): `PreToolUse` pe `Edit|Write`: refuz (exit 2) pe un `db/migration/V*.sql` deja comis (`git ls-files`), pe `.env` și pe `*-ops/keycloak/*-realm.json` care ar conține `"credentials"`; `Stop`: `mvn -q test` doar dacă `git status --porcelain` arată schimbări în `*-api/src`. `mvn verify` rămâne în „Gata când”.

Gata când (`C` cu `"capacity":1`, `TID` = fișa lui `prof@school.test`, `TID2` = a lui `prof2@school.test`, ambele din setup):

- `POST /api/enrollments {"courseId":<id>}` cu `student@school.test` → `201`, `location: /api/enrollments/<eid>`;
- aceeași cerere, a doua oară → `409`;
- aceeași cerere cu `student2@school.test` → `409`, `detail`: `Course '…' is full`;
- `PATCH /api/enrollments/<eid>/cancel` cu `student@school.test`, apoi înscrierea lui `student2@school.test` → `200`, apoi `201`; `GET /api/courses/<id> | jq .availableSeats` → `0`;
- `PUT /api/courses/<id>` cu prețul schimbat (`$ADMIN`), apoi `GET /api/enrollments/<eid2> | jq .pricePaid` cu `student2@school.test` → prețul vechi;
- `GET /api/enrollments/<eid2>` cu `student@school.test` → `404`;
- `GET /api/teaching/enrollments` cu `prof@school.test` → `200`; `jq '[.content[].courseId] | unique'` conține doar cursurile lui;
- `PATCH /api/teaching/enrollments/<eid2>/complete` cu `prof2@school.test` / cu `prof@school.test` → `404` / `200` (`status` = `COMPLETED`);
- același `complete` a doua oară → `409`;
- `DELETE /api/courses/<id>` cu `$ADMIN` (are înscrieri) → `409`;
- `GET /api/admin/enrollments?status=COMPLETED` cu `$ADMIN` / cu `$TEACHER` → `200` / `403`;
- `docker compose stop mysql; curl -s -w '\n%{http_code}' $API/api/courses; docker compose start mysql` → corpul cu `detail` `Unexpected server error` și, pe ultimul rând, `500`; în logul API apare eroarea reală (cererea durează ~1 min: timeout Hikari);
- API pornit pe baza de dezvoltare, cu profesorii și cursurile din F1–F3b în ea → pornește; `V4` și `V5` cu `success = 1`; `select count(*) from courses` ≥ 12;
- `mvn verify` → verde (inclusiv `GlobalExceptionHandlerTest`); `EnrollmentIT` are un test cu două cereri paralele pe ultimul loc: una `201`, una `409`.

## U-a — clientul: schelet, login, catalog

| | |
|---|---|
| Construiești | `online-school-client/` în stack-ul ales (React, Angular sau Vue), același ca în `online-library`: schelet, login prin Keycloak, catalogul, scrise de mână |
| Tipar din model | U1–U3 (React) și „Clienții Angular și Vue”: folderul `src/features/<feature>/` cu `types.ts`, `api.ts` și pagini (în Angular și Vue, echivalentul stack-ului), `src/lib/api.ts`, `public/config.json`. Pentru login: `keycloak-js` (`online-shop-client-react/package.json`), `public/silent-check-sso.html`, `src/lib/config.ts`, `e2e/mock-api.ts` și `e2e/auth.spec.ts` (Keycloak interceptat) |
| Piesa de trusă | skills · `<stack>-screen`, scos din catalog (primul ecran de mână) |
| Piesa e gata când | `.claude/skills/<stack>-screen/SKILL.md` există și o greșeală plantată prin prompt (un ecran cu `fetch` direct în pagină, fără `api.ts`) e prinsă |
| NEW | login OIDC cu PKCE în SPA |
| Migrări | — |
| Rute folosite | `GET /api/courses`, `GET /api/teachers`, `GET /api/users/me` |

Un singur client în `online-school-client/`, în stack-ul ales de tine (React, Angular sau Vue), același ca în `online-library`. Portul 5175, Playwright pe 5176 cu API mock-uit. Adresele nu sunt în cod: `public/config.json`, citit la pornire. `aiUrl` există de la U-a, se folosește la F6.

```json
{"apiUrl": "http://localhost:8090", "aiUrl": "http://localhost:8083", "keycloakUrl": "http://localhost:8190", "realm": "online-school", "clientId": "online-school-client"}
```

| Ecran | Ce face |
|---|---|
| login | redirect la pagina de login a realm-ului (PKCE), întoarcere în aplicație, ieșire; nu există pagină de înregistrare |
| catalog | căutare, filtru pe profesor, paginare, locuri libere; vizibil fără cont |

Ordinea: catalogul, de mână → skill-ul `<stack>-screen` scos din el. Meniul după rol vine la U-b.

Gata când:

- `cd online-school-client && npm ci && npm run lint && npm test && npm run build && npx playwright test` → verde;
- `npx playwright test --list | grep -c '›'` → cel puțin 2 (câte unul pe login și catalog);
- `curl -s -o /dev/null -w '%{http_code}' -X OPTIONS $API/api/courses -H 'Origin: http://localhost:5175' -H 'Access-Control-Request-Method: POST'` → `200`; cu `Origin: http://localhost:9999` → `403`;
- cu `npm run dev` pornit, `curl -s http://localhost:5175/config.json | jq -r .realm` → `online-school`;
- în browser, `http://localhost:5175`, catalogul fără cont → se vede;
- login ca `STUDENT` / `TEACHER` / `ADMIN` → apare numele.

## U-b — clientul: formularul, „Cursurile mele”, înscrierile, „Cursanții mei”

| | |
|---|---|
| Construiești | formularul de curs, „Cursurile mele”, ecranele de înscriere ale cursantului și „Cursanții mei” ai profesorului, în același client, prin workflow-ul `ecran-az` |
| Tipar din model | U4 (coș și comenzi) și U1–U3 pentru formular |
| Piesa de trusă | workflows · `ecran-az` |
| Piesa e gata când | `.claude/workflows/ecran-az.js` există și o greșeală plantată prin prompt (o intrare de meniu pe care rolul nu o are în contract) e prinsă de faza `reviewer` |
| NEW | — |
| Migrări | — |
| Rute folosite | `POST` / `PUT /api/courses`, `GET /api/teaching/courses`, `POST /api/enrollments`, `GET /api/enrollments`, `PATCH /api/enrollments/{id}/cancel`, `GET /api/teaching/enrollments`, `PATCH /api/teaching/enrollments/{id}/complete` |

`ecran-az` = `.claude/workflows/ecran-az.js`, cu `args` = numele ecranului. Faze: ecranul (skill `<stack>-screen`) → testul Playwright (agentul `tester`) → meniul după rol față de contract (agentul `reviewer`). Pe Pro: Dynamic workflows pornit în `/config` (https://code.claude.com/docs/en/workflows).

| Ecran | Ce face |
|---|---|
| formular curs | adminul creează și editează orice curs; profesorul își editează cursurile, fără câmpul de profesor; 409 și 403 apar ca mesaj |
| „Cursurile mele” (profesor) | lista din `GET /api/teaching/courses`, cu link spre formular |
| „Înscrie-te” (pe pagina cursului) | `STUDENT` se înscrie; la curs plin butonul e dezactivat; 409 apare ca mesaj |
| „Înscrierile mele” | lista, starea, `pricePaid`, anulare |
| „Cursanții mei” (profesor) | înscrierile la cursurile lui, filtru pe curs și stare, buton „Finalizat” |

Meniul: `STUDENT` — catalog și „Înscrierile mele”; `TEACHER` — catalog, „Cursurile mele” și „Cursanții mei”; `ADMIN` — catalog și „Curs nou”.

Gata când:

- `npm run lint && npm test && npm run build && npx playwright test` → verde;
- `npx playwright test --list | grep -c '›'` → cel puțin 6;
- în browser: `STUDENT` nu vede „Curs nou”; `TEACHER` vede „Cursurile mele”; `ADMIN` vede „Curs nou”;
- titlu duplicat în formular; același `PUT` pe cursul altui profesor → mesaj pentru 409 și pentru 403, nu pagină albă.
- în browser, curs cu `capacity: 1`, doi cursanți → al doilea vede butonul dezactivat, apoi, după anularea primului, activ;
- „Finalizat” pe o înscriere → apare `COMPLETED`, fără reîncărcarea paginii;
- `STUDENT` nu vede „Cursanții mei”; `TEACHER` nu vede cursanții altui profesor → confirmat în browser.

## O — stiva în compose, nginx ca intrare unică

| | |
|---|---|
| Construiești | `docker-compose.yaml` cu toată stiva (`api` și `client` cu `build:`), nginx ca intrare unică pe 8190, `docker-compose.local.yaml` pentru lucrul din IDE |
| Tipar din model | „Ops” (compose, `docker-compose.local.yaml`, nginx cu șablon) și rândul nginx din „Trecerea pe Keycloak”; `online-shop-ops/nginx/templates/` (inclusiv `local-upstreams.conf.template`) și serviciul `nginx` din `online-shop-ops/docker-compose.local.yaml` |
| Piesa de trusă | plugins · trusa mutată în repo-ul `mycode-plugins` (marketplace + pluginul `mycode-toolkit`), instalată din el și folosită în CI pe PR; plus skill `compose-stack` |
| Piesa e gata când | `claude plugin validate ../mycode-plugins` → `Validation passed`; pluginul instalat din marketplace (`mycode-toolkit@mycode-plugins`), `/agents` arată `mycode-toolkit:tester`; un PR din `online-school` cu o greșeală plantată prin prompt pică `claude-review`, iar O în bibliotecă se face cu `compose-stack` din plugin, cu același CI |
| NEW | nginx |
| Migrări | — |
| Rute | — (aceleași, pe `http://localhost:8190`) |

- Compose-ul de până acum devine `docker-compose.local.yaml`: `mysql`, `keycloak` și `nginx`, pentru `api` pornit din IDE. În `docker-compose.local.yaml`, `/api/` (și de la F5 `/mcp`) merg prin `upstream ide-api` / `ide-ai` din `local-upstreams.conf.template`, ca în model; `API_UPSTREAM=http://ide-api`. Poți refolosi serviciile cu `extends`, ca în model.
- Noul `docker-compose.yaml`: `mysql`, `keycloak`, `api` (`build: ../online-school-api`), `client` (`build: ../online-school-client`, publicat `5175:80`), `nginx` (`8190:80`, `API_UPSTREAM=http://api:8090`). Același `name: online-school` și aceleași volume ca fișierul local (`mysql-data`, `keycloak-data`).
- Keycloak nu mai e publicat: portul `8190` îl ia nginx; `KC_HOSTNAME=http://localhost:8190` rămâne, deci emitentul nu se schimbă; se adaugă `KC_PROXY_HEADERS=xforwarded`. `api` primește `DB_URL=jdbc:mysql://mysql:3306/online_school`, `CORS_ALLOWED_ORIGINS` și `KEYCLOAK_JWK_SET_URI=http://keycloak:8180/realms/online-school/protocol/openid-connect/certs` (din container, `localhost:8190` nu e Keycloak) și `server.forward-headers-strategy: framework`.
- Nginx (`default.conf.template` e serverul, `backend.conf.template` rutele): `/api/` → `API_UPSTREAM`; `/realms/`, `/resources/`, `/admin/` → `keycloak:8180`; `/actuator/` nerutat (404); `/` listează căile; căile nu se taie. Swagger (`/swagger-ui/**`, `/v3/api-docs/**`) nu trece prin nginx: rămâne pe portul API-ului (8090), public, ca în contract.
- Nginx, tiparul din model (`nginx/templates/`): `resolver 127.0.0.11 valid=10s` și upstream-urile în variabile (`set $api_upstream …; proxy_pass $api_upstream;`), ca nginx să pornească și când un serviciu (`ai`) nu există încă și să ia IP-ul nou după recrearea containerelor; cu variabilă `proxy_pass` nu mai taie calea, ceea ce ne convine (căile nu se taie). Resolver-ul și variabilele rămân pentru compose-ul complet (`docker-compose.yaml`); în `docker-compose.local.yaml` upstream-urile se rezolvă la pornire, fiindcă `host.docker.internal` vine din `extra_hosts`, pe care DNS-ul Docker nu îl vede.
- `restart: unless-stopped` pe serviciile din `docker-compose.yaml`.
- Antetele `X-Frame-Options` (`SAMEORIGIN`) și `X-Content-Type-Options` (`nosniff`), puse de nginx, tiparul din `security-headers.conf.template` (fără HSTS: local nu e HTTPS).
- `api` are healthcheck pe `/actuator/health` (imaginea are nevoie de `curl`); `nginx` pornește după `api` și `keycloak` healthy.
- **Plugin:** trusa trece din `.claude/` în repo-ul `mycode-plugins` (clonat lângă `agentic-ai-java`, `../mycode-plugins`), într-un singur plugin `mycode-toolkit`: `.claude-plugin/plugin.json`, `skills/`, `agents/`, `hooks/hooks.json` + scripturile lui din `hooks/`, `workflows/`; comenzile hook-urilor cu `"${CLAUDE_PLUGIN_ROOT}/hooks/<script>.sh"` (https://code.claude.com/docs/en/plugins-reference). Pluginul primește și skill-ul `diff` (review pe un diff primit pe stdin, verdict `{blocant, motive}`, ca `check-spring` din lecția de pluginuri), cerut prin prompting: întâi rândurile lui în `tests/asteptat.txt` și diff-urile de test, apoi skill-ul; `tests/` nu-l lași pe mâna lui Claude.
- **Instalare** (scope user): `/plugin marketplace add ../mycode-plugins`, `/plugin install mycode-toolkit@mycode-plugins`, `/reload-plugins`. Versiunea: tag `v0.1.0` în `mycode-plugins`; proiectele o folosesc la un tag fix.
- **CI pe PR** (`online-school/.github/workflows/ci.yml`, în rădăcina repo-ului): jobul `claude-review` cu `permissions: contents: read`, `fetch-depth: 0` și branch-ul local `main` din `origin/<baza PR-ului>`; al doilea `actions/checkout`, pe `<owner>/mycode-plugins` la `ref: v0.1.0`, în `.mycode-plugins`, cu secretul `PLUGINS_STORE_TOKEN`; Claude Code la versiunea fixată (`claude --version`); `bash .mycode-plugins/review.sh HEAD mycode-toolkit`, cu `CLAUDE_CODE_OAUTH_TOKEN` din secrets; verdictul urcat ca artefact, cu `if: always()`. Al doilea job, `claude-comment` (`needs: claude-review`, `pull-requests: write`, fără Claude), pune review-ul pe PR, cu comentariile pe linii. Workflow-ul îl ceri lui Claude cu promptul din lecția de pluginuri (ex. 6 și 7), cu numele de aici.
- **Secrete CI:** `gh secret set CLAUDE_CODE_OAUTH_TOKEN` și `gh secret set PLUGINS_STORE_TOKEN` (fine-grained, `Contents: read-only` pe `mycode-plugins`, care e privat), doar în terminal; niciodată în cod, în `.env` sau în `ci.yml`.
- `public/config.json` al clientului arată spre `http://localhost:8190` pentru `apiUrl` și `keycloakUrl`; `.env.example`: `CORS_ALLOWED_ORIGINS=http://localhost:5175`.

Gata când:

- `docker compose up -d --wait; echo $?` → `0`; `docker compose ps` arată `healthy` la `mysql`, `keycloak` și `api`;
- `API=http://localhost:8190; code $API/api/courses` → `200`;
- `curl -s $KC/realms/online-school/.well-known/openid-configuration | jq -r .issuer` → `http://localhost:8190/realms/online-school`;
- `ADMIN=$(token admin@school.test $PW); curl -s $API/api/users/me -H "$(H $ADMIN)" | jq .roles` → `["ADMIN"]` (tokenurile dinainte de O rămân valabile: emitentul nu s-a schimbat);
- `code $API/actuator/health` → `404`; `code $API/o-cale-oarecare` → `404`;
- `curl -sI $API/api/courses | grep -iE '^(x-frame-options|x-content-type-options)'` → ambele antete;
- `docker compose ps --format '{{.Service}}: {{.Ports}}' | grep -E '^(api|keycloak):'` → fără `->` (nepublicate);
- `curl -s http://localhost:5175/config.json | jq -r .apiUrl`; login în browser pe `http://localhost:5175` → `http://localhost:8190`; merge;
- `docker compose down; docker compose -f docker-compose.local.yaml up -d --wait`, cu `api` din IDE pe 8090 → `code $API/api/courses` → `200`; aceleași cursuri ca înainte (același volum MySQL);
- `docker compose -f docker-compose.local.yaml config -q` → fără erori.
- `claude plugin validate ../mycode-plugins` → `Validation passed`; `bash ../mycode-plugins/tests/ruleaza.sh` → `picate: 0`;
- `/plugin install mycode-toolkit@mycode-plugins` + `/reload-plugins` → pluginul și hook-urile în rezumat; în `claude` pornit din `online-school/`, `/agents` arată `mycode-toolkit:tester` și `mycode-toolkit:reviewer`;
- `git -C ../mycode-plugins tag` → `v0.1.0`; `gh secret list` în `online-school` → `CLAUDE_CODE_OAUTH_TOKEN` și `PLUGINS_STORE_TOKEN`;
- PR cu o greșeală plantată prin prompt (de exemplu `@Autowired` pe un câmp): `gh pr checks <branch> --watch` → `claude-review` roșu, iar PR-ul are un review cu comentariul pe linia greșită; PR fără greșeală → toate joburile verzi.

## F5 — server MCP (`online-school-ai`)

| | |
|---|---|
| Construiești | serviciu Spring separat, server MCP cu permisiuni pe unealtă, rutat în nginx |
| Tipar din model | F5 și rândurile MCP din „Trecerea pe Keycloak” (realm cu scope `mcp`, rol de client pe unealtă, `@PreAuthorize`, `tools/list` filtrat, erori); `online-shop-ai/…/mcp`, `McpServerIT`, `probe-mcp.sh` |
| Piesa de trusă | mcp · skill `mcp-tool` (în pluginul `mycode-toolkit` din `mycode-plugins`) |
| Piesa e gata când | `../mycode-plugins/plugins/mycode-toolkit/skills/mcp-tool/SKILL.md` există (tag nou în `mycode-plugins`, `ref` mutat în `ci.yml`) și o unealtă plantată prin prompt, fără `@PreAuthorize` sau fără rol de client, e prinsă |
| NEW | server MCP |
| Migrări | — |
| Rute | `POST /mcp` (Streamable HTTP, în `online-school-ai`, port 8083) |

- Serviciu Spring nou, resource server pe același emitent. `/mcp` acceptă doar tokenuri cu audiența `online-school-mcp`, adică cerute cu scope-ul `mcp`; fără token sau fără audiență → 401. Uneltele cheamă `online-school-api` cu tokenul apelantului (`SCHOOL_API_URL`), deci API-ul aplică regulile lui; `online-school-api` acceptă și tokenul cu scope `mcp`.
- **Realm:** clientul `online-school-mcp` (resursa, fără login propriu) cu un rol de client pe unealtă; scope-ul `mcp` (audiență + roluri în `resource_access.online-school-mcp.roles`), opțional pe `online-school-cli`; rolurile uneltelor compuse în `STUDENT` / `TEACHER` / `ADMIN` după tabel. La F5 realm-ul JSON nu se mai atinge; sursa e doar `keycloak/add-mcp-permissions.sh` (kcadm, idempotent, rulat și după un volum nou; tipar: `online-shop-ops/keycloak/add-mcp-permissions.sh`).
- **Unelte** (autoritatea din `online-school-ai` e `MCP_<rol>`; `@PreAuthorize` pe fiecare):

| Unealtă | Rol de client | Cheamă | Implicit |
|---|---|---|---|
| `search_courses` (`search`, `teacherId`, `page`, `size`) | `courses.search` | `GET /api/courses` | `STUDENT`, `TEACHER`, `ADMIN` |
| `get_course` (`id`) | `courses.read` | `GET /api/courses/{id}` | `STUDENT`, `TEACHER`, `ADMIN` |
| `list_teachers` | `teachers.list` | `GET /api/teachers` | `STUDENT`, `TEACHER`, `ADMIN` |
| `list_my_enrollments` | `enrollments.list-own` | `GET /api/enrollments` | `STUDENT` |
| `get_enrollment` (`id`) | `enrollments.read-own` | `GET /api/enrollments/{id}` | `STUDENT` |
| `list_teaching_enrollments` (`courseId`, `status`, `page`, `size`) | `teaching.read` | `GET /api/teaching/enrollments` | `TEACHER` |

- `tools/list` arată doar uneltele permise; o unealtă chemată fără permisiune (și una ascunsă) → rezultat MCP cu `isError: true` și `Access denied: missing permission <rol>`; argumente necunoscute → `isError: true`; erorile de protocol fără stack trace.
- **`probe-mcp.sh`** (`online-school-ops/`) ca în model (`SCHOOL_EMAIL`, `SCHOOL_PASSWORD`, `KEYCLOAK_URL`, `MCP_URL`; ultimele două implicit pe nginx, `http://localhost:8190`), plus `TOOL` și `ARGS` opționale pentru un apel de unealtă; îl scrii tu, după `online-shop-ops/probe-mcp.sh`.
- Nginx: `/mcp` → `AI_UPSTREAM` (`http://ai:8083`; în `docker-compose.local.yaml`, prin `upstream ide-ai`); `ai` intră în `docker-compose.yaml` cu `build:` și healthcheck.

Gata când (`TOKEN_MCP=$(token <email> $PW mcp)`):

- `SCHOOL_EMAIL=student@school.test SCHOOL_PASSWORD=$PW bash probe-mcp.sh` → cele 5 unelte ale cursantului (fără `list_teaching_enrollments`);
- același script cu `prof@school.test` / cu `admin@school.test` → 4 unelte / 3 unelte (`search_courses`, `get_course`, `list_teachers`);
- `code -X POST $API/mcp -H "$J"` fără token → `401`; același apel cu `-H "$(H $(token student@school.test $PW))"` (token luat fără scope `mcp`) → `401`;
- `bash keycloak/add-mcp-permissions.sh` de trei ori → cod `0` de fiecare dată;
- `TOOL=list_teaching_enrollments SCHOOL_EMAIL=student@school.test … bash probe-mcp.sh` → `isError: true`, `Access denied: missing permission teaching.read`;
- `TOOL=search_courses ARGS='{"query":"java"}' … bash probe-mcp.sh` → `isError: true` (`query` nu e în schemă; argumentul corect e `search`);
- `TOOL=list_my_enrollments` ca `student@school.test` → doar înscrierile lui;
- `TOOL=list_teaching_enrollments` ca `prof@school.test` → doar înscrierile la cursurile lui;
- din Claude Code, cu tokenul unui cursant (`claude mcp add --transport http --header "Authorization: Bearer $MCP_TOKEN" online-school http://localhost:8190/mcp`, unde `MCP_TOKEN=$(token student@school.test $PW mcp)`): „la ce cursuri sunt înscris?” → doar înscrierile cursantului din token;
- `mvn verify` în `online-school-api` și în `online-school-ai` → verde; `McpServerIT` acoperă lista filtrată, 401 și „Access denied”.

## F6 — asistent RAG (`online-school-ai`) + ecranul asistentului

| | |
|---|---|
| Construiești | indexare pe pgvector, căutare, răspuns prin Claude; ecranul asistentului în client |
| Tipar din model | F6 și U5 (asistentul în client); `online-shop-docs/knowledge/` |
| Piesa de trusă | rag · tot pluginul `mycode-toolkit` |
| Piesa e gata când | `claude plugin validate ../mycode-plugins` → `Validation passed` și `../mycode-plugins/plugins/mycode-toolkit/` conține toate piesele (skills `spring-endpoint`, `paginated-search`, `keycloak-resource-server`, `<stack>-screen`, `compose-stack`, `mcp-tool`, `diff`; agenții `tester` și `reviewer`; hook-urile; workflow-ul `ecran-az`); `bash ../mycode-plugins/tests/ruleaza.sh` → `picate: 0`; o greșeală plantată prin prompt (un răspuns RAG fără surse, sau un apel la model fără pasaje relevante) e prinsă |
| NEW | RAG (embeddings + pgvector) |
| Migrări | — (schema vectorilor ține de Spring AI, în pgvector; MySQL rămâne la `V1`–`V5`) |
| Rute | `POST /api/assistant/index`, `POST /api/assistant/ask` |

- `pgvector` (imaginea `pgvector/pgvector:pg17`, baza `online_school_ai`, port 5434) intră în ambele compose-uri; `.env.example`: `AI_DB_USERNAME`, `AI_DB_PASSWORD`, `ANTHROPIC_API_KEY` (poate rămâne goală: asistentul răspunde 503, restul merge).
- Surse: cursurile (din API) și documentele din `online-school-docs/knowledge/`.
- `POST /api/assistant/index` (`COURSE_WRITE`) → `{documents, chunks}`. `POST /api/assistant/ask` (autentificat) cu `{question}` → `{answer, sources: [{title, excerpt}]}`.
- Fără pasaje relevante, răspunde că nu știe și nu cheamă modelul (`sources` gol). Fără `ANTHROPIC_API_KEY` → 503 `The assistant is not configured: ANTHROPIC_API_KEY is missing`.
- Nginx: `/api/assistant/` → `AI_UPSTREAM`, înaintea lui `/api/`.
- Clientul: ecranul asistentului (întrebare → răspuns + surse) și `aiUrl` din `config.json` pe `http://localhost:8190`; un test Playwright pe API mock-uit.

Gata când:

- `docker compose up -d --wait; echo $?` → `0`; `pgvector` și `ai` healthy;
- `curl -s -X POST $API/api/assistant/index -H "$(H $ADMIN)" | jq '.documents >= 16'` → `true` (4 documente + cursurile din catalog);
- `POST /api/assistant/index` cu `$STUDENT` → `403`;
- `ask` cu `{"question":"În cât timp pot cere banii înapoi?"}` → `answer` conține `14`; `jq -r '.sources[].title'` conține `Politica de rambursare`;
- `ask` cu `{"question":"Ce cursuri de Java aveți?"}` → `sources` conține cursuri din catalog;
- `ask` cu `{"question":"Care e capitala Franței?"}` → `answer` spune că nu știe; `jq '.sources | length'` → `0`;
- `ask` fără token → `401`;
- în client, ecranul asistentului → sursele apar sub răspuns;
- `mvn verify` în `online-school-ai`; `npx playwright test` în client → verde.
