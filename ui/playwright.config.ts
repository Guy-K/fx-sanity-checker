import { defineConfig, devices } from "@playwright/test";

const FRANKFURTER = "http://localhost:18081";
const SERVICE = "http://localhost:18080";
const LAYOUT = "layout.spec.ts";

// Uses a browser that is already on the machine, when this names one.
const executablePath = process.env.CHROMIUM_PATH;

export default defineConfig({
  testDir: "e2e",
  fullyParallel: true,
  forbidOnly: Boolean(process.env.CI),
  reporter: [["list"], ["html", { open: "never" }]],
  use: {
    baseURL: SERVICE,
    trace: "retain-on-failure",
    ...(executablePath === undefined ? {} : { launchOptions: { executablePath } }),
  },
  projects: [
    // Goes through the screen sizes itself.
    { name: "layout", testMatch: LAYOUT, use: { ...devices["Desktop Chrome"] } },
    { name: "desktop", testIgnore: LAYOUT, use: { ...devices["Desktop Chrome"] } },
    { name: "phone", testIgnore: LAYOUT, use: { ...devices["Pixel 7"] } },
    // The narrowest screen that pages are expected to work on (WCAG 2.2, 1.4.10).
    {
      name: "narrow phone",
      testIgnore: LAYOUT,
      use: { ...devices["Pixel 7"], viewport: { width: 320, height: 640 } },
    },
  ],
  webServer: [
    {
      command: "node e2e/frankfurter.mjs",
      env: { PORT: "18081" },
      url: `${FRANKFURTER}/v1/latest`,
    },
    {
      command: `java -jar ../target/fx-sanity-checker-0.0.1-SNAPSHOT.jar --server.port=18080 --fxcheck.frankfurter.base-url=${FRANKFURTER}/v1 --fxcheck.policy.pairs.GBPUSD.max-spread-bps=50`,
      url: `${SERVICE}/actuator/health`,
    },
  ],
});
