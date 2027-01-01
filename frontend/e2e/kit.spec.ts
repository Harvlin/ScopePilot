import AxeBuilder from "@axe-core/playwright";
import { expect, test } from "@playwright/test";

const widths = [390, 834, 1440];
const screens = "../docs/frontend/screens";

for (const width of widths) {
  test(`kit at ${width}px`, async ({ page }) => {
    const errors: string[] = [];
    page.on("console", (message) => message.type() === "error" && errors.push(message.text()));
    page.on("pageerror", (error) => errors.push(error.message));
    await page.setViewportSize({ width, height: 900 });
    await page.goto("/dev/kit");
    await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
    await page.waitForLoadState("networkidle");
    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    );
    expect(overflow).toBeLessThanOrEqual(0);
    await page.screenshot({
      path: `${screens}/kit-${width}.png`,
      fullPage: true,
      animations: "disabled",
    });
    expect(errors).toEqual([]);
  });
}

test("kit has no serious accessibility violations", async ({ page }) => {
  await page.goto("/dev/kit");
  await page.waitForLoadState("networkidle");
  const results = await new AxeBuilder({ page }).analyze();
  const serious = results.violations
    .filter((violation) => violation.impact === "serious" || violation.impact === "critical")
    .map(
      (violation) => `${violation.id}: ${violation.nodes.map((node) => node.target).join(" | ")}`,
    );
  expect(serious).toEqual([]);
});

test("mock mode answers and toasts, dialogs and select work by keyboard", async ({ page }) => {
  await page.goto("/dev/kit");
  await page.getByRole("button", { name: "Toast sukses" }).first().press("Enter");
  await expect(page.getByRole("region", { name: "Notifikasi" })).toContainText("Disetujui");

  const trigger = page.getByRole("button", { name: "Dialog", exact: true }).first();
  await trigger.press("Enter");
  await expect(page.getByRole("dialog", { name: "Hapus proyek?" })).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(trigger).toBeFocused();

  await page.getByRole("combobox", { name: "Nada balasan" }).first().press("Enter");
  await expect(page.getByRole("option", { name: "Tegas" })).toBeVisible();
  await page.keyboard.press("Escape");
});

test("the entry placeholder reports the mock backend as ready", async ({ page }) => {
  await page.goto("/masuk");
  await expect(page.getByText("Layanan siap")).toBeVisible({ timeout: 15_000 });
});
