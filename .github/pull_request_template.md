## Summary
- Closes #

## Channel & Lane
- **Target branch:** `beta` / `main`
- **Area(s):** `area:...`
- **Developer:** `<name>` (lowercase, matching `dev/<name>/<issue>-<slug>`)
- **Branch:** `dev/<name>/<issue>-<slug>`
- **Agent (if used):** (e.g. Antigravity, Claude, Codex, or `none`)

## Checklist
- [ ] Stayed within the assigned `area:*` file scope (or coordinated cross-lane edits on the issue)
- [ ] If `mod/` changed: rebuilt `neoplex-core-*.jar` **once** on the target/integration branch (never overwrote with a stale branch JAR) and updated both `pack/packwiz*/index.toml` + `pack.toml` hashes
- [ ] If `launcher/` changed: ran `go vet ./... && go test ./...` and bumped `launcher/VERSION` if releasing
- [ ] If player-facing: updated `PATCH-NOTES.md` / `docs/` / `site/`
- [ ] Verified CI checks pass
