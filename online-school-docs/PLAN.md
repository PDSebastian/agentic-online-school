# online-school — planul

Școală online: cursuri ținute de profesori, la care cursanții se înscriu pe locuri limitate. Același schelet ca `online-shop` (care are și el conturile în Keycloak), cu trei diferențe: trei roluri, profesorul scrie doar la cursurile lui, iar conturile le creează doar adminul (nimeni nu se înregistrează singur).

Cursul e „AI toolkit — Java”: citești un tipar în modelul terminat (`../online-shop/`), scoți din el o piesă de trusă Claude Code (skill, agent, hook, workflow, plugin) și o folosești în `online-library`. Fiecare pas: întâi în `online-school` (al doilea exemplu, după model) → scoți piesa → o folosești în `online-library` la același pas (dovada că e generală) → abia apoi pasul următor.

## Foldere

| Folder | Ce e | Port | Apare la |
|---|---|---|---|
| `online-school-api/` | Spring Boot 4.1, Java 21, MySQL, Flyway, resource server pe tokenuri Keycloak | 8090 | F1 |
| `online-school-ai/` | Spring AI: server MCP, apoi asistent RAG pe pgvector, Claude | 8083 | F5 |
| `online-school-client/` | UN singur client, în stack-ul ales de tine (React, Angular sau Vue), același ca în `online-library`; adresele și realm-ul din `config.json`, citit la pornire | 5175 (Playwright: 5176) | U-a |
| `online-school-ops/` | `docker-compose.yaml`, `.env.example`, `keycloak/online-school-realm.json`, `create-user.sh` (F3a); `docker-compose.local.yaml` și `nginx/templates/` (`default.conf.template`, `backend.conf.template`) (O); `probe-mcp.sh` și `keycloak/add-mcp-permissions.sh` (F5) | MySQL 3307, pgvector 5434, intrarea nginx 8190 | F3a, O, F5 |
| `online-school-docs/` | planul, features, contractul API, structura bazei, documentele asistentului | — | — |

Evoluția compose-ului:

| Moment | `docker-compose.yaml` | `docker-compose.local.yaml` |
|---|---|---|
| până la F3a | `mysql` | — |
| F3a | `mysql` + `keycloak` (publicat pe 8190, realm importat) | — |
| O | stiva întreagă: `mysql`, `keycloak` (nepublicat), `api` și `client` cu `build:`, `nginx` pe 8190 | fostul compose: `mysql`, `keycloak`, `nginx` spre `api` din IDE (8090) prin `upstream ide-api` |
| F5 | + `ai` cu `build:` | `nginx` spre `ai` din IDE (8083) prin `upstream ide-ai` |
| F6 | + `pgvector` | + `pgvector` |

## Documentele

| Fișier | La ce folosește |
|---|---|
| `FEATURES.md` | ce construiești la fiecare pas: tiparul din model, migrări, rute, reguli, „Gata când” |
| `api-contract.md` | rutele, codurile, rolurile, permisiunile, autorizarea MCP, pe scurt |
| `openapi.yaml` | contractul complet, de la care pornește orice endpoint |
| `STRUCTURA_BD.md` | tabelele și migrarea în care apare fiecare |
| `knowledge/` | documentele școlii, pentru asistentul din F6 |

## Trusa

Trusa stă în repo-ul `mycode-toolkit` (config Claude), clonat pe disc ca folderul de lucru `agentic-ai-java`: `CLAUDE.md`, `.claude/`, `docs/`, iar `online-shop` / `online-school` / `online-library` clonate înăuntru. Numele sunt aceleași la toți elevii. Pluginurile stau în alt repo, `mycode-plugins`, clonat lângă `agentic-ai-java`.

Până la O piesele se construiesc în `agentic-ai-java/.claude/`, în părintele celor două repo-uri (le scoți tu, la F1 și F2: `skills/spring-endpoint` și `skills/paginated-search`), nu în `online-school/` sau `online-library/`:

| Piesă | Unde stă |
|---|---|
| skills | `agentic-ai-java/.claude/skills/<nume>/SKILL.md` |
| agenți | `agentic-ai-java/.claude/agents/<nume>.md` |
| hooks | `agentic-ai-java/.claude/settings.json` + `.claude/hooks/*.sh` |
| workflows | `agentic-ai-java/.claude/workflows/<nume>.js` |
| plugin (de la O) | repo-ul separat `mycode-plugins`, clonat lângă `agentic-ai-java` (`../mycode-plugins`): marketplace + pluginul `mycode-toolkit`, cu toată trusa mutată din `.claude/` |

Frontmatter: agent = `name`, `description`, `tools`, `model`, `skills`; skill = `name`, `description` (`templates/` lângă `SKILL.md` e opțional).

`mycode-plugins` are forma magazinului din lecția de pluginuri (`claude-ai/plugins`, `plugins-store`): `.claude-plugin/marketplace.json`, `plugins/mycode-toolkit/` (`.claude-plugin/plugin.json`, `skills/`, `agents/`, `hooks/`, `workflows/`), `review.sh`, `verdict.schema.json`, `tests/`. Marketplace-ul are numele repo-ului. Pluginul se instalează din el și rulează în CI-ul proiectelor, pe PR; lecția de pluginuri se parcurge înainte de O.

Fiecare pas are în `FEATURES.md` rândul „Piesa e gata când”: fișierul piesei există și o greșeală plantată prin prompt e prinsă, respectiv piesa e folosită în `online-library` fără explicații în plus. Casetele „Ce reții” din pași devin conținutul piesei.

## Ordinea

Aceeași în `online-school` și în `online-library`, cu aceleași nume de pași. Un pas se închide doar cu „Gata când” verificat prin rulare și cu „Piesa e gata când” îndeplinit.

Cerut înainte de U-a: lecția de client în stack-ul ales (componente, rutare, fetch) și Playwright.

| Pas | Ce construiești | Tipar din model (`online-shop-docs/FEATURES.md`) | NEW | Piesa (scoasă în școală, folosită în bibliotecă) |
|---|---|---|---|---|
| F1 | `Course` CRUD | F1 | — | skills · `spring-endpoint` |
| F2 | `Teacher` + căutare paginată | F2 | — | skills · `paginated-search` |
| F3a | Keycloak în compose (8190), realm fără înregistrare, roluri `STUDENT` / `TEACHER` / `ADMIN`, permisiuni deduse din rol în cod, `GET /api/users/me`, 401 / 403 ca `ProblemDetail`; testele de scriere din F1–F2 trec pe token | „Trecerea pe Keycloak” (resource server, `SecurityIT`) | — (Keycloak îl știi din lecția `spring-security-keycloak`, cerută înainte de curs) | agents · `tester` + skill `keycloak-resource-server` preîncărcat în el |
| F3b | „doar cursurile mele”: `V3`, profesorul legat pe `sub` la prima cerere pe o rută care are nevoie de fișă (`/users/me` nu leagă), regula de proprietar pe `PUT`, `GET /api/teaching/courses` | F4 din model („ale mele”, 404 pe resursa altuia) + `users/model/CurrentUser` | resursă legată de contul din token (proprietar) | agents · `reviewer`, read-only (contract ↔ `@PreAuthorize` + proprietar) |
| F4 | înscrieri: locuri, tranzacție, 409, `/api/teaching/*`, `/api/admin/*`, migrările `V4` și `V5`; handlerul generic 500 | F4 | — (+ handlerul 500) | hooks · gărzi pe migrări, `.env` și realm, la Stop `mvn -q test` |
| U-a | clientul: schelet, login, catalog (de mână) | U1–U3, „Clienții Angular și Vue” | login OIDC cu PKCE în SPA | skills · `<stack>-screen`, scos din catalog |
| U-b | clientul: formularul de curs, „Cursurile mele”, înscrierile, „Cursanții mei” | idem + U4 | — | workflows · `ecran-az` (skill → `tester` → `reviewer`) |
| O | stiva în compose: `api` și `client` cu `build:`, nginx ca intrare unică pe 8190; compose-ul vechi devine `docker-compose.local.yaml` | „Ops” + rândul nginx din „Trecerea pe Keycloak” | nginx | plugins · `mycode-plugins` (`mycode-toolkit`) + skill `compose-stack`, CI pe PR |
| F5 | `online-school-ai`: server MCP, token cu scope `mcp`, un rol de client pe unealtă (inclusiv una a profesorului), `/mcp` în nginx | F5 + „MCP cu permisiuni” (în „Trecerea pe Keycloak”) | server MCP | mcp · skill `mcp-tool` |
| F6 | RAG pe cursuri + `knowledge/`, ecranul asistentului în client, pgvector în ambele compose-uri | F6 + U5 | RAG (embeddings + pgvector) | rag · tot `mycode-toolkit` |

Cel mult o noțiune NEW pe pas. U-a vine după F4 ca să existe permisiunile și cursurile cu locuri; O vine după U-b ca să existe un client de pus în compose.

## Rămân doar de citit în model

Nu se construiesc în `online-school`.

| Ce | De ce nu |
|---|---|
| Swagger protejat prin `oauth2-proxy` | nu aduce nicio piesă de trusă; `openapi.yaml` se citește direct din fișier; aici `/swagger-ui/**` și `/v3/api-docs/**` rămân publice |
| monitorizarea (Prometheus, Grafana, Tempo, Loki) | ține de traseul proiectului final, nu de trusă |
| serverul cu HTTPS (`docker-compose.server.yaml`, certificate) | deploy-ul are lecția lui |
| al doilea și al treilea client | un singur client e destul ca să exersezi skill-ul de ecran |
| imaginile în Docker Hub | compose-ul tău construiește local; publicarea ține de model |
| suita e2e `online-shop-e2e/` | se citește, nu se construiește |
| descoperirea OAuth pentru MCP (`/.well-known/…`, login din Claude Code prin browser) | tokenul pus în antet ajunge pentru „Gata când”; descoperirea cere în plus un client MCP public |

## Reguli

- Contractul din `openapi.yaml` nu se schimbă ca să se potrivească codului; codul se potrivește contractului.
- Schema doar prin Flyway (`ddl-auto: validate`); o migrare aplicată nu se editează, se adaugă alta. Numerotarea e în `STRUCTURA_BD.md`.
- **Pornirea API-ului pe baza de dezvoltare face parte din „Gata când”**, la fiecare pas cu migrare, nu doar `mvn verify`. Testele pornesc mereu o bază goală și nu prind o migrare care pică peste date. Capcana din F2: `V2` adaugă `teacher_id BIGINT NOT NULL` peste `courses`; pe o bază cu cursuri `mvn verify` era verde, dar API-ul nu pornea (Flyway marca `V2` cu `success = 0`, iar `teachers` rămânea creat, fiindcă MySQL nu are DDL tranzacțional). `V2__create_teachers.sql` scrisă așa (coloană `NOT NULL` și cheie străină într-un singur pas, fără completare) nu pornește peste cursuri existente; la F2 baza de dezvoltare se resetează. Regula pentru migrările viitoare: o coloană obligatorie pe un tabel cu rânduri se scrie în trei pași (coloană nulabilă → completare → `NOT NULL`); de exemplu, pentru `courses.teacher_id`: `ADD COLUMN teacher_id BIGINT NULL`, `UPDATE courses SET teacher_id = <id-profesor-gazdă>`, `MODIFY teacher_id BIGINT NOT NULL`, apoi cheia străină. Verifici cu datele de probă din pașii de dinainte încă în bază, nu cu baza resetată.
- **O singură stivă pornită odată.** `docker-compose.yaml` și `docker-compose.local.yaml` folosesc aceleași porturi (3307, 8190) și aceleași volume: înainte să pornești celălalt fișier sau stiva celuilalt proiect, `docker compose down` (fără `-v`, ca să-ți păstrezi datele). Recomandare de resurse, nu conflict de porturi: Testcontainers pornește singur un MySQL și un Keycloak pe porturi aleatorii, deci `mvn verify` merge și cu stiva ta pornită; dacă mașina e strâmtă, oprește stiva înainte de `mvn verify` și de Playwright, fiindcă Keycloak, `ai` cu modelul de embeddings și clientul se adună pe aceeași mașină.
- MySQL fixează parolele la prima pornire (crearea volumului): completezi `.env` ÎNAINTE de primul `docker compose up`; dacă ai greșit, `docker compose down -v` și iei de la capăt.
- Secretele (`KEYCLOAK_ADMIN_PASSWORD`, `ANTHROPIC_API_KEY`, parolele bazelor) doar din variabile de mediu; `.env` nu se comite. Fișierul de realm din ops nu conține utilizatori, parole sau `credentials`; realm-ul de test (`online-school-api/src/test/resources/keycloak/online-school-test-realm.json`) are utilizatori cu parolă, doar pentru teste.
- Conturile le creează doar adminul, în consola Keycloak sau cu `create-user.sh`; înregistrarea e oprită. API-ul nu are rute de login sau de înregistrare și nu ține parole.
- Permisiunile se deduc din rolul din token, în cod, și nu se moștenesc între roluri: adminul nu primește permisiunile cursantului. Doar adminul creează și șterge cursuri.
- Trei niveluri de teste pe fiecare pas de backend: unit, `@WebMvcTest` (doar stratul web, cu `addFilters = false` de la F3a), integrare (`*IT`); de la F3a încolo cu token real de la Keycloak (Testcontainers), fără `@WithMockUser`; permisiunile se verifică în `SecurityIT` (ce acoperă fiecare nivel: `FEATURES.md`, F3a).
- `delete` întoarce `void` cu 204; mapper static; id `Long`.
- Mesajele de eroare ale API-ului în engleză, ca `ProblemDetail`; la 500, fără mesajul excepției.
- Până la O adresele din „Gata când” sunt pe `http://localhost:8090`; de la O pe intrarea nginx, `http://localhost:8190` (emitentul tokenurilor rămâne `http://localhost:8190/realms/online-school`).
- Fără comentarii în cod, cu excepția Arrange / Act / Assert în teste.
- `mvn`, nu `mvnw`.
- Commit-uri în engleză, Conventional Commits cu scope-ul feature-ului (`feat(enrollments): …`).
