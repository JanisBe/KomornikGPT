# KomornikGPT

Aplikacja do wspólnych rozliczeń (w stylu Splitwise). Użytkownicy zakładają grupy, dodają wydatki i przelewy, a system liczy kto komu ile jest winien. Obsługiwane są wiele walut z kursami NBP.

Wersja produkcyjna: [komornik.uno](https://komornik.uno)

Projekt jest w toku. Szczegóły dla osób rozwijających kod są w [agents.md](agents.md).

## Co potrafi

- Rejestracja e-mail/hasło, logowanie Google i Facebook, klucze dostępu (WebAuthn)
- Sesja JWT w ciasteczkach HTTP-only (access + refresh) i ochrona CSRF
- Grupy z członkami, walutami, zaproszeniami i opcjonalnym publicznym linkiem podglądu
- Wydatki z podziałem kwot, pożyczkami i zwrotami (`LOAN` / `REPAYMENT`)
- Notatki i załączniki przy wydatkach, historia zmian i cofanie ostatniej operacji
- Pulpit, analityka per waluta, eksport XLSX
- Aplikacja Android (Kotlin, Jetpack Compose) korzystająca z tego samego API
- PWA z Service Workerem

## Stack

| Warstwa | Technologia |
|---------|-------------|
| Backend | Java 25, Spring Boot 4.2.1, Spring Security, JPA, Flyway, PostgreSQL |
| Frontend | Angular 22, Angular Material 3, TypeScript 6, Vitest |
| Android | Kotlin, Jetpack Compose (`android/`) |
| Poczta | Spring Mail (lokalnie MailDev) |
| Metryki | Actuator, Micrometer, Prometheus |

## Szybki start

Wymagania: JDK 25, Maven Wrapper z repozytorium, Node z pnpm, Docker.

```bash
# Baza i MailDev
docker compose up -d

# Skopiuj .env.example do .env i uzupełnij sekrety lokalne
# Backend (profil local, port 8080)
./mvnw spring-boot:run -DskipFrontend=true

# Frontend (port 4200, proxy /api → 8080)
cd src/main/frontend/komornik-gpt
pnpm start
```

MailDev: [http://localhost:1080](http://localhost:1080)  
PostgreSQL: `localhost:55434`, baza `komornik`

Pełny pakiet (backend + frontend):

```bash
./mvnw clean package
```

## Testy

```bash
# Backend bez frontendu
./mvnw test -DskipFrontend=true

# Frontend
cd src/main/frontend/komornik-gpt
pnpm test --watch=false
pnpm lint
```

Część testów regresji wymaga jednorazowej bazy PostgreSQL. Ustaw `KOMORNIK_TEST_DB=jdbc:postgresql://127.0.0.1:PORT/komornik_test` oraz `SPRING_DATASOURCE_USERNAME` i `SPRING_DATASOURCE_PASSWORD`, potem uruchom `./mvnw test -DskipFrontend=true`.

Android: [android/README.md](android/README.md).

## Układ repozytorium

```
KomornikGPT/
├── src/main/java/com/janis/komornikgpt/   Backend Spring Boot
├── src/main/frontend/komornik-gpt/        Frontend Angular
├── src/main/resources/db/migration/       Migracje Flyway
├── android/                               Aplikacja Android
├── docker-compose.yml                     Lokalny PostgreSQL i MailDev
├── docker-compose-prod.yml                Produkcja
└── agents.md                              Dokumentacja dla agentów i deweloperów
```

## API

Klienci web i Android wołają `/api/v1/...`. Dla starszych wydań zostają aliasy `/api/auth`, `/api/pwd`, `/api/users`, `/api/groups` i `/api/expenses`. Dokumentacja OpenAPI jest generowana przez springdoc (`/v3/api-docs`, `/swagger-ui.html`).

## Licencja i kontakt

Aplikacja działa pod adresem [komornik.uno](https://komornik.uno).
