import { defineConfig } from "@playwright/test";

const PORT = 3100;

export default defineConfig({
  testDir: "./e2e",
  timeout: 90_000,
  // One worker keeps screenshot runs from competing for the single server.
  workers: 1,
  reporter: "list",
  use: { baseURL: `http://localhost:${PORT}`, channel: "chrome" },
  webServer: {
    // A production build with the mock API, plus the dev kit for screenshot QA.
    command: `npx next build && npx next start -p ${PORT}`,
    url: `http://localhost:${PORT}`,
    timeout: 300_000,
    reuseExistingServer: true,
    env: { ENABLE_KIT: "1", NEXT_PUBLIC_API_MODE: "mock" },
  },
});
