# Neoplex Core (`neoplexcore`)

Server-side NeoForge 1.21.1 mod that enforces the server's rules. Players never install it: a fix is one jar
swap on the host and a restart. Design: [`../docs/custom-mod.md`](../docs/custom-mod.md).

## Build

```
./gradlew build          # jar in build/libs/, runs unit tests
```

Needs Java 21. Open Parties and Claims and Numismatics are compile-only dependencies fetched from Modrinth.

## Install

Copy `build/libs/neoplex-core-<version>.jar` into the server's `mods/` folder. Settings are created on first
start in `config/neoplexcore-server.toml` and reload when the file is saved.

## Commands

The player and government commands are listed on the website: https://spikemendan.github.io/neoplex/commands.html

## Tests

* Unit tests: `./gradlew test`.
* Bot test: `e2e/test.js` starts a minimal server (NeoForge, Open Parties and Claims and this jar, with the ledger
  economy) and drives two bot players through every rule the mod enforces.
  Run `cd e2e && npm install && node test.js /path/to/test-server`.
