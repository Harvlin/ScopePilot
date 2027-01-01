import { defineConfig, globalIgnores } from "eslint/config";
import nextVitals from "eslint-config-next/core-web-vitals";
import nextTypescript from "eslint-config-next/typescript";
import jsxA11y from "eslint-plugin-jsx-a11y";
import prettier from "eslint-config-prettier";

const config = defineConfig([
  ...nextVitals,
  ...nextTypescript,
  // eslint-config-next already registers the jsx-a11y plugin, so only the rules are added.
  { rules: jsxA11y.flatConfigs.recommended.rules },
  {
    rules: {
      "react/no-danger": "error",
    },
  },
  prettier,
  globalIgnores([
    ".next/**",
    "next-env.d.ts",
    "lib/api/schema.d.ts",
    "public/mockServiceWorker.js",
  ]),
]);

export default config;
