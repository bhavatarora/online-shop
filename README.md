# HappyBag online shop

Online shop for one company in India: Spring Boot backend, Next.js frontend, PostgreSQL.

This folder, `C:\workdir\online-shop`, is the code and the git repository. The design and the build
tracker are kept outside it, in `C:\workdir` (`LLD.md`, `HLD.md`, `PROGRESS.md`, `PROGRESS.html`).

## Project layout

One Maven project (`online-shop`, made with Spring Initializr) with two modules. Open this folder in your
IDE as a Maven project.

```
online-shop\
  pom.xml            parent: Spring Boot, Java 25, modules backend and frontend
  mvnw, mvnw.cmd     Maven wrapper (downloads its own Maven)
  backend\           shop-backend: Spring Boot app, com.shop.* modules
  frontend\          shop-frontend: Next.js app; Maven runs npm for it
  brand\             logo
  tools\             setup-db.sql
```

Next.js runs as its own Node server (server-side pages for speed and search engines), so it stays its
own module and, later, its own container.

## One-time setup (Windows PowerShell)

Git and Node 24 must already be installed. Maven comes with the project (`mvnw`). Then:

```powershell
winget install Microsoft.OpenJDK.25
winget install PostgreSQL.PostgreSQL.17 --interactive    # choose the postgres password; keep port 5432
winget install axllent.mailpit                           # test mailbox
```

Open a new terminal afterwards. The Java 25 installer sets the Windows `JAVA_HOME` to Java 25.
If `.\mvnw -version` shows another Java, set it for that terminal only:
`$env:JAVA_HOME = (Get-ChildItem "C:\Program Files\Microsoft\jdk-25*" | Select-Object -Last 1).FullName`

**Databases.** In `C:\workdir\online-shop`, run the setup script once. It asks for the postgres password,
then for two new passwords that you choose, for `shop_owner` and `shop_app`:

```powershell
& "C:\Program Files\PostgreSQL\17\bin\psql.exe" -U postgres -f tools/setup-db.sql
```

**Settings.** Copy `.env.example` to `.env` and enter the two passwords you just chose.
`.env` is never committed.

```powershell
Copy-Item .env.example .env
notepad .env
```

**Antivirus that checks HTTPS (Avast on this computer).** Java does not trust Avast's certificate, so Maven
cannot download. Tell Maven on this computer to use the Windows certificates. The file is not committed:

```powershell
Set-Content -Encoding ascii .mvn\jvm.config "-Djavax.net.ssl.trustStoreType=Windows-ROOT"
```

**Build once** (downloads Maven, Node and all libraries, runs all tests):

```powershell
cd C:\workdir\online-shop
.\mvnw verify
```

## Daily work

Use one terminal for each of these.

| Terminal | Folder | Command | Address |
|---|---|---|---|
| Mailbox | any | `mailpit` | http://localhost:8025 |
| Backend | `C:\workdir\online-shop` | `.\mvnw -pl backend spring-boot:run "-Dspring-boot.run.profiles=local"` | http://localhost:8090 |
| Frontend | `C:\workdir\online-shop\frontend` | `npm run dev` | http://localhost:3000 |

Open http://localhost:3000.

**Prototype (session 2):** the shop and admin pages show sample data from `frontend/lib/sample-data.ts`
and save nothing, so the backend is not needed to look at them. Admin pages: http://localhost:3000/admin.
Later sessions replace the sample data with the real API.

Ports: the backend uses **8090** (8080 is taken by Apache on this computer). Its health check is on the
management port **8081**, which is not public: http://localhost:8081/actuator/health

## Tests

- Everything: `.\mvnw verify` in `C:\workdir\online-shop`: backend tests (database `shop_test`), frontend unit tests, lint and build
- Backend only: `.\mvnw -pl backend verify`
- Frontend unit tests only: `npm test` in `frontend\`

## Test logins

Login uses a simulated Google page locally (from session 4).
Admin: `admin@example.com`. Customers: `ravi@example.com`, `priya@example.com`.
