# AGENTS.md — Multi-Agent Playbook for Neoplex

This repository uses GitHub Issues, PRs, and labels to coordinate parallel agents without file conflicts or stale JAR regressions.

## Branches & Channels

| Branch | Purpose | Auto-release |
|---|---|---|
| `main` | Live release for players and servers | `launcher-v*` (`latest`), `core-v*` (`--latest=false`) |
| `beta` | Single shared beta integration & playtest branch (`Neoplex Launcher Beta` / `Neoplex Server Beta`) | `launcher-beta-v*` (`--prerelease --latest=false`), `Neoplex Core` CI build |
| `dev/<name>/<issue>-<slug>` | Short-lived task branch for any developer or agent working for them (lowercase `<name>`, e.g. `dev/spikemendan/201-protection-fee`, `dev/spikygummy/202-quest-harvest`), branched off `beta` | CI builds & tests only |
| `agent/<issue>-<slug>` | **Headless automation only** (no human owner, e.g. scheduled CI bots), branched off `beta` | CI builds & tests only |

Rules:
- **Ask for the developer name first:** Before creating a branch, claiming an issue, or editing files, **every AI agent must ask the user which developer name (`<name>`) to work under** (if not already provided in the conversation). Use lowercase `dev/<name>/<issue>-<slug>` for the branch — never guess a name or silently default to `agent/`.
- **Branch off `beta`** for upcoming pack work, or off `main` for live hotfixes.
- **Avoid permanent personal integration branches** (like long-lived per-person branches); they drift on binary `neoplex-core-*.jar` files and `index.toml` hashes. Merge to `beta` (or use `NEOPLEX_PACK_URL` for one-off branch testing) and playtest in `Neoplex Launcher Beta`.
- **Delete merged/superseded branches** once merged into `beta` or `main` (check open PRs before deleting an unmerged branch).
- **Never merge an older feature branch's rebuilt `pack/packwiz*/mods/neoplex-core-*.jar` over a newer integration branch.** If two branches modify `mod/`, merge source first and rebuild the JAR **once** on the integration branch, then update `index.toml` and `pack.toml` hashes.
- Do not open duplicate/parallel draft PRs for already-merged work. Mark replaced PRs with `status:superseded` and close them (or link them to the replacement PR).

## Ownership Lanes (Avoid Parallel Conflicts)

Each task issue carries one primary `area:*` label. Stay within your lane's paths so parallel agents can run concurrently:

| Label | Owned paths |
|---|---|
| `area:mod` | `mod/**` (Java source, mixins, resources, unit & e2e tests) |
| `area:launcher` | `launcher/**`, `.github/workflows/launcher.yml` |
| `area:pack` | `pack/**` (packwiz manifests, configs, quests, recipes, generated JARs) |
| `area:site` | `site/**`, `docs/**`, `PATCH-NOTES.md` |
| `area:ci` | `.github/**`, `AGENTS.md` |

If your task must touch a second lane (for example, rebuilding `neoplex-core-*.jar` into `pack/` after editing `mod/`), add that lane's label and coordinate via the issue thread so no other agent edits those files simultaneously.

## Issue & PR Workflow

1. **Confirm developer name:** If not already stated, ask the user which developer name (`<name>`) to work under (`dev/<name>/<issue>-<slug>`).
2. **Draft a schema first:** Before creating branches or editing code/configs (for any new request, feature, market/price change, migration, UI layout, or launcher change), present a clear schema table (add/remove/keep, values, exclusions, owned files, and acceptance criteria) and wait for owner confirmation.
3. **Turn the schema into GitHub issue(s):** Once confirmed, create (or update) scoped GitHub issue(s) containing the approved schema, primary `area:*` label, target branch, and acceptance criteria — check there is no conflicting `status:in-progress` issue in the same `area:*` lane. Skip creation only when working an already-filed `status:ready` + `agent-ready` issue whose schema is already agreed.
4. **Claim the issue(s):** Swap `status:ready` → `status:in-progress` and post a short comment with your `dev/<name>/<issue>-<slug>` branch name and intended files before editing.
5. **Work & verify:**
   - **Mod (`mod/`):** `./gradlew build --no-daemon` (compiles + runs JUnit tests). Run `mod/e2e/test.js` when changing gameplay/economy rules.
   - **Launcher (`launcher/`):** `go vet ./... && go test ./...`. Build scripts support `beta` (`./build-windows.sh beta`, `./build-windows.sh server beta`, `./build-mac.sh beta`, `./build-linux.sh beta`).
   - **Pack (`pack/`):** Verify `pack/packwiz/mods/neoplex-core-*.jar` and `pack/packwiz-server/mods/neoplex-core-*.jar` match byte-for-byte and that `index.toml` and `pack.toml` SHA256 hashes match.
   - **Docs (`PATCH-NOTES.md`, `docs/`, `site/`):** Keep player-facing changes accurate and note Safe Zone / balance / UI changes under the right pack version.
6. **Open a PR:** Link the issue (`Closes #<n>`), set labels to match `area:*` + `status:review`, target `beta` (or `main` for hotfixes), and complete the PR checklist.
7. **If blocked:** Swap to `status:blocked` (and add `needs-human` if an owner decision is required) and comment with the exact blocker and next option.

## Release Rules

- **Launcher:** Bump `launcher/VERSION`. Push to `beta` for a beta pre-release (`launcher-beta-v*`, `--prerelease --latest=false`), or merge to `main` for a live release (`launcher-v*`, `--latest`). Keep all non-launcher releases marked `--latest=false` so download links never break.
- **Neoplex Core:** Bump `mod_version` in `mod/gradle.properties`, merge to `main`. GitHub Actions builds and publishes `core-v*` with `--latest=false`.
- **Whole-foods / Vintage / Quests:** Check `pack/server-config` matches both `pack/packwiz/config` and `pack/packwiz-server/config` after regenerating quests or editing shared mod configs.

## UI-First Rule (J Menu Over Commands)

- **Neoplex is moving away from slash commands.** Put player-facing and operator-facing features, toggles, and status views in the **J Menu** (`mod/src/main/java/dev/neoplex/core/net/*Menu.java` / `NeoplexScreen`) whenever possible instead of adding new commands.
- Keep existing chat commands only as thin backing actions for J Menu buttons, console/automation hooks (e.g. dedicated-server `/update`), or admin utilities.
- Player-facing docs (`site/`, `PATCH-NOTES.md`, J Menu notes) should point players to the **J Menu** path (e.g. `J → Prices → Shipping`, `J → Bounties`, `J → Admin → Tools`) rather than telling them to type chat commands.
