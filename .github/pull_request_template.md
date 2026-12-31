## Summary
- Closes #

## Channel & Lane
- **Target branch:** `beta` / `main`
- **Area(s):** `area:...`
- **Agent / thread:** (branch name)

## Checklist
- [ ] Stayed within the assigned `area:*` file scope (or coordinated cross-lane edits on the issue)
- [ ] If `mod/` changed: rebuilt `neoplex-core-*.jar` **once** on the target/integration branch (never overwrote with a stale branch JAR) and updated both `pack/packwiz*/index.toml` + `pack.toml` hashes
- [ ] If `launcher/` changed: ran `go vet ./... && go test ./...` and bumped `launcher/VERSION` if releasing
- [ ] If player-facing: updated `PATCH-NOTES.md` / `docs/` / `site/`
- [ ] Verified CI checks pass
