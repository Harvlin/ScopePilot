# ScopePilot frontend

```bash
cp .env.example .env.local
pnpm install
pnpm dev        # http://localhost:3000, component kit at /dev/kit
```

| Script                                     | Does                                                                                                                    |
| ------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------- |
| `pnpm typecheck`, `pnpm lint`, `pnpm test` | Static checks and unit tests                                                                                            |
| `pnpm e2e`                                 | Builds in mock mode, then runs browser tests and writes screenshots to `../docs/frontend/screens` (needs Google Chrome) |
| `pnpm gen:api`                             | Regenerates `lib/api/schema.d.ts` from `../docs/openapi.json`                                                           |

`NEXT_PUBLIC_API_MODE=mock` runs the whole API in the browser. Add `?mockError=findings`, `findings:429` or `findings:network` to a page URL to force a failure.

`fixtures/*.json` are copied byte for byte to `backend/src/main/resources/demo/`; a unit test fails if they differ.
