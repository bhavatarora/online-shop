# HappyBag online shop

Online shop for one company in India: customers log in with Google and pay online or cash on delivery; admins manage
products, stock, orders, customers and settings.

## Project layout

One Maven project with two modules. Open the project folder in your IDE as a Maven project.

```
pom.xml          parent: Spring Boot 4, Java 25, modules backend and frontend
mvnw, mvnw.cmd   Maven wrapper (downloads its own Maven)
backend/         Spring Boot app (com.shop.* modules), Flyway scripts, PostgreSQL 17
frontend/        Next.js app; Maven runs npm for it
brand/           logo
tools/           setup-db.sql
```

The frontend runs as its own Node server (server-side pages), so it stays a separate module and, later, a separate
container.

## One-time setup

Needs Git, Node 24, Java 25 and PostgreSQL 17, plus Mailpit as a test mailbox. Maven comes with the project. On
Windows, for example:

```powershell
winget install Microsoft.OpenJDK.25
winget install PostgreSQL.PostgreSQL.17 --interactive    # choose the postgres password
winget install axllent.mailpit
```

Open a new terminal afterwards and check that `./mvnw -version` (Windows: `.\mvnw -version`) shows Java 25. If it
shows another Java, point `JAVA_HOME` to Java 25 in that terminal.

1. **Databases.** In the project folder, run the setup script once as the PostgreSQL superuser. It asks for that
   password, then for two new passwords you choose, for `shop_owner` (runs database changes) and `shop_app` (used by
   the application):

   ```
   psql -U postgres -f tools/setup-db.sql
   ```

2. **Settings.** Copy `.env.example` to `.env` and enter the two passwords. `.env` is never committed.

3. **Build once** (downloads Maven, Node and all libraries, runs all tests): `./mvnw verify`.

**If Maven cannot download** with a certificate error ("PKIX path building failed"): some antivirus programs check
HTTPS with their own certificate, which Java does not trust. On Windows, let Maven use the Windows certificates by
creating `.mvn/jvm.config` (not committed) containing:

```
-Djavax.net.ssl.trustStoreType=Windows-ROOT
```

## Daily work

Use one terminal for each of these, in the project folder:

| What | Command | Address |
|---|---|---|
| Test mailbox | `mailpit` | http://localhost:8025 |
| Backend | `./mvnw -pl backend spring-boot:run "-Dspring-boot.run.profiles=local"` | http://localhost:8090 |
| Frontend | `npm run dev` (in `frontend/`; the first time `npm install`) | http://localhost:3000 |

Open http://localhost:3000; the admin pages are at http://localhost:3000/admin.

- **Ports:** the backend listens on 8090 (set `SERVER_PORT` to change it); its health check and metrics are on the
  private port 8081 (http://localhost:8081/actuator/health). If you change the backend port, start the frontend with
  `BACKEND_URL=http://localhost:<port>`.
- **API (local only):** Swagger UI at http://localhost:8090/api/v1/swagger-ui. The frontend's TypeScript client in
  `frontend/lib/api` is generated from the API description in every build.
- **Saved so far:** login and sessions, My account (name, phone, addresses), the admin pages for products, photos, stock
  and customers, the admin Settings with PIN codes, the public product
  pages with search, the cart, the checkout and My orders. A visitor's cart is only in their browser; at login it is
  merged into the cart saved for the customer. The admin order pages and the bell still show sample data from
  `frontend/lib/sample-data.ts`.
- **Demo products:** a local shop without any product gets 12 demo products with photos and stock at the start. To add
  them next to your own products, start the backend once with `SHOP_DEMO_DATA=add`; `SHOP_DEMO_DATA=off` adds none.
- **Product photos** are stored in `backend/data/images` (not committed); set `SHOP_IMAGES_FOLDER` to use another folder.
  The database only holds their names, so keep the folder and the database together.

- **Payments:** locally a simulator takes the place of a payment provider (test pages titled "Test payment"; no money is
  moved). In production there is no online payment until a real provider is added. `SHOP_WEBHOOK_SECRET` signs the
  provider's messages; the simulator has its own default. A provider that cannot send a custom host header can use
  `/api/v1/payments/webhook/<provider>/<tenant-id>`; the tenant ID chooses the shop.
- **Settings and PIN codes** can only be saved within 5 minutes after the login (10 in production); later, the shop asks
  the admin to log in again and keeps what was typed.

## Login

Locally, **Log in → Continue with Google** opens a simulated Google page titled **Test login** (no password).
Choose a test account, or "Use another account" with any name and email:

| Account | Email | Role |
|---|---|---|
| Admin | `admin@example.com` | admin (listed in `shop.admin-emails`, verified email) |
| Ravi Kumar | `ravi@example.com` | customer |
| Priya Sharma | `priya@example.com` | customer |
| Unverified Tester | `unverified@example.com` | customer (email not verified) |

Sessions are kept in PostgreSQL (cookie `SHOP_SESSION`). Local time limits: logged out after 30 minutes without
activity and 2 hours after login at the latest. For short limits (2 and 10 minutes), set `SHOP_SESSION_IDLE=2m` and
`SHOP_SESSION_MAX=10m` in the backend's terminal before starting it.

**Real Google login:** add `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` to `.env` and start the backend with
`SHOP_LOGIN_PROVIDER=google`. The callback address is each shop's public URL plus `/api/v1/auth/google/callback`; register
every shop's callback at Google.

## Shops

Each shop is served on its own hostname; `localhost` (and `127.0.0.1`) is the default shop. Platform admins, listed in
`SHOP_PLATFORM_ADMIN_EMAILS` (local default `admin@example.com`), create and change shops through
`/api/v1/admin/tenants`. Saving there needs a login from the last 5 minutes (10 in production), like settings. A shop's
own admins can use its admin pages but cannot list or change other shops.

## Database

The backend applies the Flyway scripts in `backend/src/main/resources/db/migration` at start, as `shop_owner`; it runs
only scripts the database has not seen yet. The application itself works as `shop_app`, which can only read and change
rows. Each module has its own schema; Spring's session and event tables are in `public`. Look at it with any
PostgreSQL tool (pgAdmin comes with PostgreSQL), database `shop`.

## Tests

- Everything: `./mvnw verify` — backend tests (on the database `shop_test`), frontend unit tests, lint and build.
- Backend only: `./mvnw -pl backend verify`. Frontend unit tests only: `npm test` in `frontend/`.
- The five end-to-end flows in a browser, on a phone-sized screen: `npm run e2e` in `frontend/`. Once, first:
  `npx playwright install chromium`. They start their own copy of the shop, so daily work is not touched: a backend
  on port 8092 with the database `shop_test`, the frontend on port 3002 and a Mailpit on ports 8026 and 1026. Port
  8092 must be free. A failed flow leaves screenshots and a trace in `frontend/test-results`; the report is in
  `frontend/playwright-report`.
