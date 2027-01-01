# KomornikGPT — Project Reference for AI Agents

> **Purpose:** This file is the primary reference document for AI coding assistants working in this repository.  
> Keep it up to date when adding new modules, changing major dependencies or patterns.

---

## 1. Project Overview

**KomornikGPT** is a full-stack shared-expense management application (think Splitwise).  
Users create *groups*, add *expenses*, and the app calculates who owes whom using configurable split strategies and
multi-currency exchange rates (NBP API).

Key features:

- Email/password registration + Google & Facebook OAuth2 login + WebAuthn passkeys
- JWT-based session management (access + refresh tokens in HTTP-only cookies)
- Multi-currency expenses with automatic exchange rate fetching
- Expense settlement calculations, including LOAN and REPAYMENT transfers
- Dashboard, activity history with undo, and per-currency analytics
- Expense notes and attachments
- PWA (Progressive Web App) with Service Worker
- Native Android client in `android/`
- Email notifications (Spring Mail)
- Prometheus metrics (Actuator + Micrometer)
- springdoc OpenAPI UI at `/swagger-ui.html`

---

## 2. Repository Layout

```
KomornikGPT/
├── src/
│   ├── main/
│   │   ├── java/com/janis/komornikgpt/   ← Backend (Spring Boot)
│   │   ├── frontend/komornik-gpt/        ← Frontend (Angular)
│   │   └── resources/                    ← application*.properties
│   └── test/
├── android/                              ← Kotlin / Jetpack Compose client
├── pom.xml                               ← Maven root (manages both)
├── Dockerfile.native                     ← Production GraalVM executable
├── Dockerfile                            ← JVM alternative (Spring AOT, Leyden and C1)
├── docker-compose.yml                    ← Local PostgreSQL and MailDev
├── docker-compose-prod.yml               ← Production app on mojaVM
├── .github/deploy.sh                     ← Remote deployment and rollback
├── prometheus.yml
├── README.md                             ← Human-facing project overview
└── agents.md                             ← THIS FILE
```

---

## 3. Backend

### 3.1 Technology Stack

| Item        | Value                                                    |
|-------------|----------------------------------------------------------|
| Language    | Java 25                                                  |
| Framework   | Spring Boot 4.2.1                                        |
| OpenAPI     | springdoc-openapi 3.1.1                                  |
| Build tool  | Maven 3.9.9                                              |
| Database    | PostgreSQL 42.7.x (driver)                               |
| ORM         | Spring Data JPA / Hibernate                              |
| Security    | Spring Security + JJWT 0.13.0 + OAuth2 Client + WebAuthn |
| HTTP client | Spring `RestClient` (spring-boot-starter-restclient)     |
| Utilities   | Lombok 1.18.48                                           |
| Email       | Spring Mail                                              |
| Metrics     | Micrometer + Prometheus                                  |
| Templating  | Thymeleaf (email templates)                              |
| Testing     | JUnit 5, Spring Boot Test, Spring Security Test          |

### 3.2 Backend Root

```
src/main/java/com/janis/komornikgpt/
├── KomornikApp.java          ← @SpringBootApplication entry point
│
├── auth/                     ← Authentication & security
│   ├── AuthRestController.java
│   ├── AuthService.java
│   ├── JwtAuthenticationFilter.java
│   ├── JwtTokenProvider.java
│   ├── RefreshTokenService.java
│   ├── CustomOAuth2UserService.java
│   ├── OAuth2AuthenticationSuccessHandler.java
│   ├── OAuth2AuthenticationFailureHandler.java
│   ├── WebAuthnAuthenticationSuccessHandler.java
│   ├── MobileSignInService.java / GoogleMobileSignInService.java
│   ├── JpaUserCredentialRepository.java
│   ├── JpaPublicKeyCredentialUserEntityRepository.java
│   ├── WebAuthnCredential.java / WebAuthnCredentialRepository.java
│   ├── HttpCookieOAuth2AuthorizationRequestRepository.java
│   ├── CookieUtils.java
│   ├── SpaWebFilter.java             ← Forwards unknown paths to index.html (SPA)
│   ├── JwtAuthenticationEntryPoint.java
│   ├── RefreshToken.java / RefreshTokenRepository.java
│   └── LoginRequest.java / CurrentUserResponse.java
│
├── config/                   ← Cross-cutting Spring configuration
│   ├── SecurityConfig.java   ← Main Spring Security filter chain
│   ├── SecurityBeansConfig.java
│   ├── OpenApiConfig.java    ← springdoc cookie auth scheme
│   ├── AndroidCredentials.java / AndroidAssetLinksController.java
│   ├── SlowOperationTimingFilter.java / EndpointLatencyReporter.java
│   ├── HttpsRedirectConfig.java
│   └── WebConfig.java        ← CORS / MVC config
│
├── expense/                  ← Expense domain
│   ├── DashboardRestController.java / DashboardService.java / DashboardDto.java
│   ├── InsightsRestController.java / ActivityService.java / AnalyticsService.java
│   ├── ExpenseRestController.java
│   ├── ExpenseNoteRestController.java / ExpenseNoteService.java
│   ├── CategoryPreferenceRestController.java / CategoryPreferenceService.java
│   ├── ExpenseService.java
│   ├── ExpenseValidator.java         ← Amount, membership, currency, splits, transfers
│   ├── ExpenseSettlementService.java
│   ├── ExpenseRepository.java / ExpenseReadRepository.java
│   ├── ExpenseCategoryService.java
│   ├── NBPExchangeService.java       ← Fetches PLN exchange rates from NBP API
│   ├── ExchangeRateRepository.java
│   ├── Expense.java / ExpenseDto.java
│   ├── ExpenseSplit.java / ExpenseSplitDto.java
│   ├── Currency.java (enum) / ExpenseCategory.java (enum)
│   └── Settlement.java / SettlementDto.java
│
├── group/                    ← Group domain
│   ├── GroupRestController.java
│   ├── GroupPreferenceRestController.java / GroupPreferenceService.java
│   ├── GroupService.java
│   ├── GroupRepository.java
│   ├── Group.java / GroupDto.java
│   ├── CreateGroupRequest.java
│   └── UpdateGroupRequest.java
│
├── user/                     ← User domain
│   ├── UserRestController.java
│   ├── UserService.java
│   ├── UserRepository.java
│   ├── PasswordRestController.java
│   ├── User.java / UserDto.java
│   └── Role.java (enum)
│
├── mail/                     ← Email sending and verification tokens
│   ├── EmailService.java
│   └── VerificationToken.java / VerificationTokenRepository.java
│
└── exception/                ← Global exception handling
```

### 3.3 Backend Patterns & Conventions

- **Layered architecture:** `Controller → Service → Repository`. No cross-layer skipping.
- **DTO pattern:** Entities are never exposed directly; use `*Dto` / `*Request` / `*Response` records or classes.
- **Database schema:** Flyway migrations live in `src/main/resources/db/migration`. Hibernate uses
  `update` locally and `validate` in production. Group activity starts with V4. V5 adds group_preferences and
  expense_notes. V6 stores category preferences. V7 normalizes users.email to lowercase
  and rejects collisions. V8 allows LOAN and REPAYMENT in expenses.category. V9 initializes the pooled
  verification_token_seq for fresh Flyway schemas.
  V10 assigns a fixed purpose to each verification token. Legacy links keep the UUID and original expiry.
  For pre-V10 rows, enabled users map to password reset (including OAuth), inactive users awaiting a password
  to setup and other inactive users to confirmation. The original intent cannot be recovered if account state
  changed. UserService verifies purpose and status under a token lock. Recovery locks the user, replaces
  expired tokens and dispatches the appropriate email after commit. Confirmation and reset links last 24h,
  setup links 48h. Never use a caller-provided purpose to reinterpret an existing token.
  A recovery request can resend the same unexpired link after five minutes without extending its expiry.
  Silent invitations do not issue tokens. Credential changes revoke outstanding verification links.
- **Flat packages per domain:** All classes for a domain live in one package (no sub-packages like `controller/`,
  `service/`). New domains should follow the same convention.
- **REST controllers:** Return `ResponseEntity<T>`. Annotated with `@RestController`. Path prefix `/api/v1/...`.
  Controllers remain the behavioral source of truth. springdoc also publishes `/v3/api-docs` and `/swagger-ui.html`;
  `OpenApiConfig` marks cookie auth and the public GET/POST paths.
- **API compatibility:** Angular and Android use /api/v1. Preserve legacy aliases for auth, pwd, users,
  groups and expenses for released clients. Expense searches by payer are limited to the viewer's memberships.
  ExpenseValidator checks currency, membership, exact totals and transfer recipients on create and update.
- **Security:** All REST endpoints under `/api/**` require authentication unless explicitly permitted.  
  Browser and Android clients store JWTs in HTTP-only cookies. `JwtAuthenticationFilter` reads the cookie first and
  still accepts a `Bearer` Authorization header as fallback.  
  Spring Security `csrf.spa()` uses the XSRF-TOKEN cookie and X-XSRF-TOKEN header. Legacy Android session bootstrap
  exceptions are scoped in `SecurityConfig`. Public GETs include auth bootstrap, username/email checks, email
  confirmation, WebAuthn, and group/expense reads that present a non-empty `viewToken`.
  `GET /api/v1/users` currently returns every account to any signed-in caller; Android uses that list when editing
  groups. `GET /api/v1/users/{id}` and `/{userId}/friends` are not limited to the caller. Group create/update accepts
  an arbitrary member `userId`. Document these as current behavior when changing user or group APIs.
- **OAuth2:** Google and Facebook providers. Success handler issues the usual JWT cookies and redirects to
  `{frontend.url}/auth/callback`. The authorization request is stored in the `oauth2_auth_request` cookie.
- **SPA routing:** `SpaWebFilter` forwards non-API, non-asset requests to `index.html` so Angular routing works on
  refresh.
- **Lombok:** Used for `@Data`, `@Builder`, `@Slf4j`, `@RequiredArgsConstructor` etc. Do **not** add custom `equals`/
  `hashCode` on JPA entities.
- **Testing:** Use Mockito for service unit tests. Controller and security slices may use `@WebMvcTest`; the current
  suite mostly uses focused unit tests plus `@SpringBootTest` PostgreSQL regressions gated on `KOMORNIK_TEST_DB`.
  Prefer `@MockitoBean` on Boot 4 tests.

---

## 4. Frontend

### 4.1 Technology Stack

| Item         | Value                                             |
|--------------|---------------------------------------------------|
| Language     | TypeScript 6.0                                    |
| Framework    | Angular 22 (standalone components)                |
| UI Library   | Angular Material 22 (Material 3)                  |
| HTTP         | Angular `HttpClient` with functional interceptors |
| State        | Angular Signals (preferred) + RxJS                |
| Styling      | SCSS (component-scoped)                           |
| PWA          | Angular Service Worker (`ngsw-worker.js`)         |
| Locale       | Polish (`pl-PL`), MAT_DATE_LOCALE set globally    |
| Excel export | SheetJS (xlsx)                                    |
| Testing      | Vitest + jsdom                                    |
| Linting      | angular-eslint + typescript-eslint                |

### 4.2 Frontend Root

```
src/main/frontend/komornik-gpt/
├── src/
│   └── app/
│       ├── app.component.ts        ← Root component (minimal, just router-outlet)
│       ├── app.config.ts           ← ApplicationConfig (providers, interceptors, PWA)
│       ├── app.routes.ts           ← Top-level lazy routes
│       │
│       ├── layout/
│       │   └── layout.component.ts ← Shell with toolbar, sidenav, PWA install prompt
│       │
│       ├── core/                   ← Singleton services, guards, interceptors, models
│       │   ├── services/
│       │   │   ├── auth.service.ts
│       │   │   ├── expense.service.ts
│       │   │   ├── group.service.ts
│       │   │   ├── user.service.ts
│       │   │   ├── password.service.ts
│       │   │   ├── social-auth.service.ts
│       │   │   ├── webauthn.service.ts
│       │   │   ├── notification.service.ts  ← Centralised MatSnackBar wrapper
│       │   │   ├── theme.service.ts
│       │   │   ├── excel-export.service.ts
│       │   │   ├── dashboard.service.ts
│       │   │   ├── insights.service.ts
│       │   │   ├── expense-tools.service.ts
│       │   │   └── category-preferences.service.ts
│       │   ├── guards/
│       │   │   └── auth.guard.ts
│       │   ├── interceptors/
│       │   │   └── auth.interceptor.ts      ← Attaches credentials, handles 401
│       │   ├── models/                      ← TypeScript interfaces/types
│       │   └── config/
│       │
│       └── features/               ← Feature modules (lazy-loaded)
│           ├── insights/           ← Group activity, undo and per-currency analytics
│           ├── dashboard/          ← Signed-in home, balances, transfers and recent expenses
│           ├── auth/               ← Login, Register, OAuth callback, password flows
│           ├── groups/             ← Groups list, group details, group form
│           ├── expenses/           ← Add/view/edit expenses, my-expenses, dialogs
│           ├── profile/            ← Profile management
│           └── about/
│
├── angular.json
├── package.json
└── tsconfig.json
```

### 4.3 Frontend Patterns & Conventions

- **Standalone components only.** No `NgModule`. All components use `standalone: true` with explicit `imports: []`.
- **Control flow syntax:** Use the modern Angular control flow (`@if`, `@for`, `@switch`) — **never** `*ngIf` / `*ngFor`
  structural directives.
- **Lazy loading:** Every feature route uses `loadComponent()`. No eagerly loaded feature components.
- **Signals over BehaviorSubject** for component-level state. Use `signal()`, `computed()`, `effect()`. RxJS is still
  used for HTTP streams.
- **Services are `providedIn: 'root'`** (singleton). No lazy-provided services unless specifically scoped to a dialog.
- **Notifications:** Always use `NotificationService` for user-facing snackbar messages — never inject `MatSnackBar`
  directly in components.
- **Loading states:** Use `signal<boolean>(false)` for async loading indicators, not plain boolean properties.
  New and edited screens should follow that rule; a few older auth templates still use plain fields.
- **HTTP:** All API calls go through services in `core/services/`. Components do not call `HttpClient` directly.
- **Auth interceptor:** Automatically adds `withCredentials: true` to every request. Handles 401 by redirecting to
  `/login`.
- **CSRF:** Angular's built-in XSRF handling configured in `app.config.ts` (`XSRF-TOKEN` cookie → `X-XSRF-TOKEN`
  header).
- **Theming:** Material 3 uses `mat.theme` in `src/styles.scss`. `ThemeService` sets `data-theme` on the document root.
  The teal palette uses light/dark CSS tokens. Manrope is bundled via `@fontsource-variable/manrope`. The environment
  diagnostics route `/o` matches only in non-production builds.
- **Shared UI:** Use standalone components in `src/app/shared/ui/` for group and expense cards, balances, category
  selection, mobile navigation and page states. Spread `responsiveDialog` into large form dialog configs. CSS switches
  to full screen at 768px.
- **Dashboard:** `/dashboard` loads `GET /api/v1/dashboard` for the authenticated user's memberships. Transfers use the
  existing settlement algorithm per group and currency. Only `?pln=true` requests an NBP estimate. The dashboard links
  to the eight most recently updated expenses and the full change history.
- **Insights:** `GET /api/v1/activity` uses a descending ID cursor. `POST /api/v1/activity/{id}/undo` reverses the
  author's latest eligible unpaid expense operation if it is still the newest group event. Group deletion cascades to
  its history. `GET /api/v1/analytics` provides expense shares and monthly balance movements for current memberships.
  Analytics keeps currencies separate and uses integer minor units in the UI.
- **Testing:** Run Vitest with jsdom via `pnpm test --watch=false`. Adhere to modern Angular testing practices, using
  `TestBed` combined with
  Component Harnesses (e.g. for Angular Material) where possible.
- **Group preferences:** GET/PUT /api/v1/groups/preferences stores the signed-in member’s pins, archive,
  icon and color. Keep the 30 group icon IDs in GroupPreferenceDto, shared/ui/group-icons.ts and
  Android GroupIcons.kt aligned. Deploy API validation before releasing new icon IDs. Group and
  category icons use local Tabler Icons Outline 3.65.0 paths and Android vector drawables with
  Tabler-Icons-LICENSE.txt in web public and Android assets.
  Archiving keeps balances intact. Share links use qrcode-generator locally.
- **Category preferences:** V6 stores per-user auto-selection and rules with history cutoffs. GET/PUT
  `/api/v1/category-preferences` ranks current expenses by the latest categorization actor in group_activity.
  Legacy payer-only votes have reduced weight and do not count toward three verified choices. Recent votes
  carry more weight. The Angular form matches the ranked names locally, including typos (suggest only).
  Profile manages overrides and forgetting. Account-scoped offline suggestions expire after 24 hours.
- **Transfers:** V8 allows LOAN and REPAYMENT in expenses.category. Web and Android use the existing
  split form with one other group member receiving the full amount. Both count in group settlements
  and balance history. Exclude them from consumption statistics and category suggestions.
- **Quick entry:** `quick-expense.ts` parses Polish expense descriptions locally. A leading group name
  selects a membership on the full page. Dialogs stay in their group. Enter fills the editable form
  and triggers category suggestions. Only the normal submit action checks duplicates and saves.
- **Expense tools:** ExpenseToolsService scopes browser drafts and recent categories to the user.
  Drafts exclude file data. ExpenseFiltersComponent handles list search, sorting and grouping.
  POST /api/v1/expenses/similar checks for duplicates. POST /api/v1/expenses/with-note saves a new
  expense and first comment or attachment atomically. Members can use /api/v1/expenses/{id}/notes
  for comments and up to ten JPG, PNG or PDF attachments (8 MiB each). Undo restores detached notes.

---

## 5. Build & Run

### Local Development (separate processes)

```bash
# Backend: Spring Boot dev server (port 8080, default profile: local)
./mvnw spring-boot:run -DskipFrontend=true

# Frontend: Angular dev server (port 4200, proxies /api to 8080)
cd src/main/frontend/komornik-gpt
pnpm start           # → ng serve (uses environment.ts & proxy.conf.json)
```

### PostgreSQL regression tests

Set KOMORNIK_TEST_DB to jdbc:postgresql://127.0.0.1:PORT/komornik_test for an isolated disposable
PostgreSQL database, set SPRING_DATASOURCE_USERNAME and SPRING_DATASOURCE_PASSWORD in the process,
then run ./mvnw test -DskipFrontend=true. ExpenseIsolationTest applies migrations, validates the schema,
checks payer visibility, API aliases and token rollback. TokenRecoveryIntegrationTest checks the V10 backfill,
recovery, transaction rollback and concurrent requests. Both require the dedicated test URL.

### Full Build (backend packages frontend)

```bash
# Runs pnpm install + pnpm run build, copies dist into Spring Boot static resources
./mvnw clean package
```

### Docker

```bash
# Native production image and isolated integration test
./mvnw clean package -Pdocker-build,native
cp target/Komornik-*.jar target/app.jar
docker build -f Dockerfile.native -t komornik-native:test .
# Requires Chrome for the virtual WebAuthn authenticator.
npm install --prefix target/passkey --ignore-scripts --no-audit --no-fund playwright-core@1.66.1
NODE_PATH="$PWD/target/passkey/node_modules" bash .github/smoke-native.sh

# JVM alternative
./mvnw clean package -Pdocker-build
cp target/Komornik-*.jar target/app.jar
docker build -t komornikgpt .

# Local infrastructure for the separate Spring Boot and Angular processes
docker compose up -d
```

### Maven Profiles

| Profile               | Frontend build script | Use case                                   |
|-----------------------|-----------------------|--------------------------------------------|
| *(none)*              | `pnpm run build`      | Default build (prod)                       |
| `docker-build`        | `pnpm run buildProd`  | Production Spring AOT initializer          |
| `docker-build,native` | `pnpm run buildProd`  | Also package GraalVM reachability metadata |
| `docker-local`        | `pnpm run buildDev`   | Local Docker image                         |

---

## 6. Configuration Files

| File                                               | Purpose                                                             |
|----------------------------------------------------|---------------------------------------------------------------------|
| `.env.example`                                     | Template for environment variables (committed to git)               |
| `.env`                                             | Local secrets and environment variables (gitignored, auto-loaded)   |
| `src/main/resources/application.properties`        | Shared base config (defaults, JPA, springdoc, JWT, OAuth endpoints) |
| `src/main/resources/application-local.properties`  | Local profile overrides (PostgreSQL localhost, MailDev, debug)      |
| `src/main/resources/application-prod.properties`   | Prod profile overrides (HTTPS, secure cookies, SMTP, metrics)       |
| `src/main/frontend/komornik-gpt/src/environments/` | Angular environment files (`environment.ts`, `environment.prod.ts`) |
| `docker-compose.yml`                               | Local PostgreSQL 15 (55434) and MailDev (SMTP 1025, UI 1080)        |
| `docker-compose-prod.yml`                          | Production app, TLS, health check and log rotation                  |
| `prometheus.yml`                                   | Prometheus scrape config                                            |

---

## 7. Key Domain Concepts

| Term           | Description                                                                                                       |
|----------------|-------------------------------------------------------------------------------------------------------------------|
| `Group`        | A shared-expense group. Has members, available currencies, a default currency, and expenses.                      |
| `Expense`      | A single expenditure assigned to a group. Has a payer, amount, currency, category, and splits.                    |
| `ExpenseSplit` | Represents how much each member owes for a given expense.                                                         |
| `Settlement`   | Calculated result of who should pay whom to balance out debts in a group.                                         |
| `Currency`     | Java enum of supported currencies. Exchange rates are fetched from NBP API and cached in `ExchangeRate` entities. |
| `RefreshToken` | Server-side stored token paired with a short-lived JWT access token for session renewal.                          |
| `LOAN` / `REPAYMENT` | Transfer categories. One other member receives the full amount. They settle balances and stay out of consumption stats. |
| `VerificationToken` | Single-purpose email link: confirmation, password setup, or password reset. |

---

## 8. CI/CD

- Maven's docker-build profile runs Spring Boot process-aot with prod. Keep bean conditions consistent at
  build and runtime. Deployments default to native. Select jvm in Run workflow to rebuild the JVM variant.
  Both images run as UID 10001 with a 384 MiB heap limit. Only the JVM image trains Leyden and uses C1.
- Dockerfile.native compiles the unpacked Spring Boot JAR on the CI runner for compatible Linux AMD64 CPUs.
  Custom resource, reflection and serialization metadata lives under src/main/resources/META-INF/native-image.
  The native smoke test uses isolated PostgreSQL, MailDev and a disposable TLS certificate to check startup,
  Flyway, the Angular shell, password login and dashboard access before publication. smoke-passkey.cjs
  registers a virtual Chrome credential and signs in with a fresh cookie jar. smoke-domain.cjs checks
  refresh without an access token and exercises two members, expenses, notes, undo and settlement.
  Hibernate runs Maven bytecode enhancement at process-classes before Spring AOT. Keep expense
  and group to-one associations lazy, fetch relations used by DTOs explicitly and run native smoke tests.
  Dashboard and settlement reads aggregate payments and shares separately. Analytics uses PostgreSQL
  aggregation to avoid materializing the full entity graph.
  Run `bash .github/smoke-native.sh --benchmark IMAGE` with Docker and Node for an isolated 10,000-expense
  test. Compare images sequentially on an idle host. Each endpoint gets two warmups and five measured
  requests. SQL counts average all seven. VmHWM is cumulative for the process.
  Production Prometheus http.server.requests uses SLO buckets. The Micrometer observation handler
  logs nearest-rank P50/P95/P99 in milliseconds every minute for active API routes and known login
  callbacks, grouped by method, URI template and status. window_requests covers the latest 512
  samples within 15 minutes per series (up to 512 series), new_requests counts calls since the last
  report. process_counters shows cumulative GC and Linux page faults. Slow operations include
  process-wide deltas, which may include concurrent requests. A negative counter means unavailable.
  Compare matching routes and statuses under similar load. Do not average percentiles across reports.
  Deployment logs include PID 1
  memory at health check time. Compare memory again at similar uptime and traffic.

- Slow OAuth callbacks and expense creation emit stage timings with a server-generated request ID. Hibernate JDBC
  acquisition and statement timings are nested measurements. Logs contain durations and stage names without SQL or user data.

- GitHub Actions workflow in `.github/workflows/`
- Pipeline: build Maven (with frontend) → build Docker image → push to registry → deploy
- Production runs as a single Docker container serving both backend API and Angular SPA as static resources.
- PWA uses Angular's generated worker. PwaUpdateService checks on resume, reconnect and hourly while
  visible. Reload only on user confirmation. SpaWebFilter sets no-transform on direct index.html,
  ngsw.json and ngsw-worker.js requests to preserve integrity through Cloudflare. After deployment,
  compare the public index.html SHA-1 against hashTable["/index.html"] in the public ngsw.json.
- On deploy, build.yml sends docker-compose-prod.yml and the image digest to .github/deploy.sh on mojaVM.
  Edit the versioned Compose here. The script validates it and pulls the image before replacing
  /home/opc/docker-compose.yml. If startup fails it restores the prior Compose and local image.
- Keep /home/opc/.env, .deploy.env (APP_IMAGE), certs/ and logs/ on the VM. For a fresh host populate .env
  with SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME, DB_PASSWORD, ANDROID_APP_LINKS_RELEASE_SHA256,
  SSL_KEY_STORE_PASSWORD, MAIL_HOST, MAIL_PORT, MAIL_USERNAME, MAIL_PASSWORD, JWT_SECRET and provider
  credentials referenced in docker-compose-prod.yml. The first upgrade imports the JDBC URL, database
  username and Android fingerprint from the old Compose when absent. Never commit their values.
  Production Compose currently overrides the profile's Hibernate validate setting with update.

## 9. Android

- Android library versions are managed in `android/gradle/libs.versions.toml`. Release builds use R8 and resource
  shrinking.

- `android/` is a separate Gradle project using Kotlin and Jetpack Compose.
- It calls the Spring Boot API for accounts, groups, expenses, settlements and profiles. Native XLSX export uses
  Android's share sheet.
- Browser authentication for Android uses the Angular `/mobile-auth` route and a one-time Spring Boot code bound to an
  app-generated verifier.
- Android passkey login uses Credential Manager on API 28+ over HTTPS and the existing Spring WebAuthn endpoints.
  AndroidCredentials derives Digital Asset Links and WebAuthn origins from signing fingerprints. Debug passkey
  trust requires explicit opt-in on a test domain. Enrollment and fallback login use the browser.
- Android Google sign-in uses Credential Manager. Spring Boot verifies the Google ID token and a single-use nonce before
  issuing the usual Komornik session. See the Android README for OAuth client setup.
- The release APK checks GitHub Releases on startup and opens the Android package installer on request. The Android workflow
  publishes tags `android-N` with `versionCode = N + 2` and `versionName = 0.3.N` using the workflow run number.
- The default backend is `https://komornik.uno`. Set `-PkomornikDebugUrl=http://10.0.2.2:8080` to target the local
  server from the emulator in a debug build.
- See [android/README.md](android/README.md) for build and installation commands.

- Android home and bottom navigation live in Workspace.kt. WorkspaceRepository handles dashboard, analytics,
  preferences, activity and note endpoints through KomornikApi's shared cookie and CSRF handling.
  HistoryViewModel owns pagination and undo. EntryTools and ExpenseFilters implement local parsing and filtering.
  Group QR codes use ZXing Core locally. Android regression scenarios are in android/PARITY.md.
- MainViewModel coordinates authentication, navigation and serialized requests. AccountActions, GroupActions,
  ExpenseActions and SettlementActions handle feature operations. SessionHttp owns cookies, CSRF, refresh
  and multipart transport. Models.kt contains shared API types. For local device integration see android/PARITY.md.
- Android uses HybridTheme (Hybrid.kt) with bundled Manrope, light and dark palettes, locally drawn balance
  cards and charts. Group rows use member initials and preferred icons and colors.
  Dashboard.kt owns the signed-in home. Group and settlement screens share memberBalances in Models.kt.


- ExpenseAmounts.kt and Angular expense-amount.ts distribute remainder cents one per member in order.
  Android FormSnapshot.kt stores the editable draft without attachments. ExpenseSelectors.kt contains
  reusable menus. Angular expense-form.mapper.ts maps draft and request fields. Analytics groups by
  categoryCode and displays category. Legacy responses fall back to the label.
