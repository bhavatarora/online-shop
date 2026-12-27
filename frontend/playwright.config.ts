import path from "node:path";
import { defineConfig, devices } from "@playwright/test";

/*
 * The five flows of the final check, on a phone-sized screen. They run against their own copy of the shop so they
 * never touch daily work: a backend on port 8092 with the test database shop_test (which the backend tests empty and
 * rebuild), a production build of the frontend on port 3002, and a Mailpit of their own on ports 8026 and 1026.
 */
export const E2E = {
  shop: "http://localhost:3002",
  backend: "http://localhost:8092",
  mailpit: "http://localhost:8026",
};

const backendEnv = {
  DB_NAME: "shop_test",
  SERVER_PORT: "8092",
  MANAGEMENT_PORT: "8083",
  SHOP_PUBLIC_URL: E2E.shop,
  SHOP_BACKEND_URL: E2E.backend,
  MAIL_PORT: "1026",
  // The backend tests leave their own repeatable fixture migration in shop_test; it is not part of the local app.
  SPRING_FLYWAY_IGNORE_MIGRATION_PATTERNS: "*:missing",
  // Emails and refunds are sent by jobs; short waits keep the flows quick.
  SHOP_JOBS_SENDEMAILS: "3s",
  SHOP_JOBS_SENDREFUNDS: "3s",
};

export default defineConfig({
  testDir: "./e2e",
  // The flows share one shop; one after the other keeps them independent of each other's timing.
  workers: 1,
  fullyParallel: false,
  timeout: 180_000,
  expect: { timeout: 15_000 },
  retries: 0,
  reporter: [["list"], ["html", { open: "never", outputFolder: "playwright-report" }]],
  globalSetup: "./e2e/global-setup.ts",
  use: {
    ...devices["Pixel 7"],
    baseURL: E2E.shop,
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
  },
  webServer: [
    {
      command: "mailpit --listen 127.0.0.1:8026 --smtp 127.0.0.1:1026",
      url: `${E2E.mailpit}/api/v1/info`,
      reuseExistingServer: true,
      timeout: 30_000,
    },
    {
      // The full path: the shell Playwright starts does not look for programs in the current folder.
      command: `"${path.resolve(__dirname, "..", process.platform === "win32" ? "mvnw.cmd" : "mvnw")}" -q -pl backend spring-boot:run "-Dspring-boot.run.profiles=local"`,
      cwd: "..",
      url: `${E2E.backend}/api/v1/shop-info`,
      env: backendEnv,
      reuseExistingServer: true,
      timeout: 300_000,
    },
    {
      // The address of the backend is fixed when the frontend is built.
      command: "npx next build && npx next start -p 3002",
      url: E2E.shop,
      env: { BACKEND_URL: E2E.backend, SHOP_PUBLIC_URL: E2E.shop },
      reuseExistingServer: true,
      timeout: 600_000,
    },
  ],
});
