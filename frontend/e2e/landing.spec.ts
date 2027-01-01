import AxeBuilder from "@axe-core/playwright";
import { expect, test, type Page } from "@playwright/test";

const screens = "../docs/frontend/screens";

function collectErrors(page: Page) {
  const errors: string[] = [];
  page.on("console", (message) => message.type() === "error" && errors.push(message.text()));
  page.on("pageerror", (error) => errors.push(error.message));
  return errors;
}

/** Scrolls in steps so scroll-driven and lazy content reaches its state. */
async function scrollThrough(page: Page) {
  const { height, viewport } = await page.evaluate(() => ({
    height: document.body.scrollHeight,
    viewport: window.innerHeight,
  }));
  for (let y = 0; y < height; y += viewport / 2) {
    await page.evaluate((top) => window.scrollTo(0, top), y);
    await page.waitForTimeout(60);
  }
}

const expectNoOverflow = async (page: Page) =>
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    ),
  ).toBeLessThanOrEqual(0);

async function shotAt(page: Page, selector: string, name: string, offset = 0) {
  await page.evaluate(
    ([target, extra]) => {
      const node = document.querySelector(target as string)!;
      window.scrollTo(0, node.getBoundingClientRect().top + window.scrollY + (extra as number));
    },
    [selector, offset] as const,
  );
  await page.waitForTimeout(1200);
  await page.screenshot({ path: `${screens}/landing-${name}.png` });
}

for (const [width, height] of [
  [360, 760],
  [390, 844],
  [834, 1112],
  [1440, 900],
  [1920, 1080],
] as const) {
  test(`landing at ${width}px`, async ({ page }) => {
    const errors = collectErrors(page);
    await page.setViewportSize({ width, height });
    await page.goto("/");
    await page.waitForTimeout(2200);
    await page.screenshot({ path: `${screens}/landing-${width}-hero.png` });
    await expectNoOverflow(page);

    await page.evaluate((top) => window.scrollTo(0, top), height * 1.7);
    await page.waitForTimeout(700);
    await page.screenshot({ path: `${screens}/landing-${width}-statement.png` });

    await scrollThrough(page);
    await expectNoOverflow(page);
    await shotAt(page, "#replay", `${width}-split`);
    await shotAt(page, "#temuan", `${width}-bento`);
    await shotAt(page, "#persetujuan", `${width}-approval`);
    await shotAt(page, "#alur", `${width}-workflow`);
    await shotAt(page, "footer", `${width}-footer`);
    expect(errors).toEqual([]);
  });
}

test("reduced motion shows final text with no pin", async ({ page }) => {
  await page.emulateMedia({ reducedMotion: "reduce" });
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto("/");
  await expect(page.locator("h1 [data-ch]").first()).toHaveCSS("color", "rgb(255, 255, 255)");
  const statementHeight = await page
    .locator("#statement")
    .evaluate((node) => (node as HTMLElement).offsetHeight);
  expect(statementHeight).toBeLessThan(600);
  await expect(page.locator("header").getByRole("link", { name: "Buka demo" })).toBeVisible();
  await scrollThrough(page);
  await page.evaluate(() => window.scrollTo(0, 0));
  await page.screenshot({
    path: `${screens}/landing-1440-reduced-motion.png`,
    fullPage: true,
  });
});

test("has no serious accessibility violations", async ({ page }) => {
  await page.emulateMedia({ reducedMotion: "reduce" });
  await page.goto("/");
  await scrollThrough(page);
  await expect(page.getByRole("button", { name: "Setujui" })).toBeVisible();
  const results = await new AxeBuilder({ page }).analyze();
  const serious = results.violations
    .filter((violation) => violation.impact === "serious" || violation.impact === "critical")
    .map(
      (violation) => `${violation.id}: ${violation.nodes.map((node) => node.target).join(" | ")}`,
    );
  expect(serious).toEqual([]);
});

test("the replay autoplays once, pauses and steps by keyboard", async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto("/");
  await scrollThrough(page);
  const replay = page.getByRole("region", { name: "Rekaman investigasi" });
  await replay.scrollIntoViewIfNeeded();
  const steps = replay.getByRole("list", { name: "Langkah investigasi" }).getByRole("button");
  await expect.poll(() => steps.count(), { timeout: 20_000 }).toBeGreaterThan(1);

  await replay.getByRole("button", { name: "Jeda" }).press("Enter");
  const paused = await steps.count();
  await page.waitForTimeout(2000);
  expect(await steps.count()).toBe(paused);

  await steps.first().press("Enter");
  await expect(steps.first()).toHaveAttribute("aria-pressed", "true");
  await expect(replay.getByText("source: kontrak-toko-kopi.txt")).toBeVisible();

  await replay.getByRole("button", { name: "Ulangi" }).press("Enter");
  await expect.poll(() => steps.count()).toBeLessThan(paused);
});

test("editing an approved draft voids the approval", async ({ page }) => {
  await page.goto("/");
  await scrollThrough(page);
  const draft = page.getByLabel("Draf change order");
  await draft.scrollIntoViewIfNeeded();
  await page.getByRole("button", { name: "Setujui" }).click();
  await expect(page.getByText("Persetujuan terkunci pada isi ini")).toBeVisible();
  await draft.press("End");
  await draft.pressSequentially("!");
  await expect(page.getByText("Persetujuan tidak berlaku, setujui lagi")).toBeVisible();
});

test("the navbar demo link appears after the statement", async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto("/");
  const cta = page.locator("header [inert]");
  await expect(cta).toHaveCount(1);
  await page.evaluate(() => window.scrollTo(0, window.innerHeight * 1.6));
  await expect(cta).toHaveCount(0);
});
