# AGENTS.md — guidance for AI coding agents

> **Read this first.** This is the authoritative, current orientation for any AI
> agent (or human) working in this repo. Where this file and the older docs
> (`README.md`, `.clinerules`) disagree, **this file wins** — see "Doc drift"
> at the bottom. Keep this file short and current.

## What this project is

GitReviewer is a **Java 21 / Spring Boot** multi-module Maven app that reviews
GitHub pull requests. The core idea: **deterministically** find which lines of a
PR changed (diff-parser), map those lines to Java AST structure (java-parser),
then apply coding-convention and complexity rules to those specific sections
(rule-engine) — instead of dumping the whole PR at an LLM and getting
inconsistent, vibes-based reviews.

## Build & verify (the commands you actually need)

```bash
# Full build + all tests (~10s when cached)
mvn clean package

# Quick tests for one module (e.g. the diff-parser we're working on)
mvn -pl diff-parser test

# Format code — THIS is the real formatter (bound to process-sources)
mvn spotless:apply

# Format a single file
mvn spotless:apply -DspotlessFiles=".*MyClass.java"
```

- **Java 21.** Spring Boot **4.2.0** — a single `<spring-boot.version>` property
  in the root `pom.xml`. Bump it there, nowhere else.
- **Checkstyle is NON-blocking** (`failOnViolation=false`). It logs violations
  but the build still says `BUILD SUCCESS`. Do not chase checkstyle noise;
  `mvn spotless:apply` is the formatter that matters.

## Module map

| Module | Purpose |
|---|---|
| `finding-schema` | Core data models for review findings |
| `llm-finding-schema` | LLM-specific extensions to the finding schema |
| `java-parser` | Java AST parsing (JavaParser) — structure: which method/field a change lands in |
| `diff-parser` | Unified-diff parsing → domain model. **The deterministic foundation; current focus.** |
| `github-connector` | GitHub API integration for PRs |
| `rule-engine` | Framework for analysis rules |
| `outputs` | Finding formatting / rendering |
| `bootstrap-app` | Main Spring Boot application |

**Data flow:** github-connector (get PR changes) → diff-parser (which lines
changed) → java-parser (what structure those lines are in) → rule-engine (apply
rules to those sections) → outputs.

## The diff-parser contract (current focus)

The diff-parser must **accurately** report which lines changed. The product is
the **affected hunk in the target (new) file** — "in the new file you touched,
lines 10–20" — so a rule can attach to the AST construct that range lands in.

Hard rules:

- **No "voodoo" fields.** Every field in the domain model must be genuinely,
  correctly populated. A field that cannot be correctly derived is a bug — drop
  it or make it an explicit caller-supplied input. (Example:
  `DiffedFile.repositoryPath` is currently just a duplicate of `filePath` —
  flagged for removal.)
- **Totals (`totalAdditions` / `totalDeletions`) are secondary**, but if we
  expose them they must be derived from the structured parse — never from
  raw-text `+`/`-` line counting.
- **Acceptance tests** assert the exact target-side line ranges that changed:
  0-based indices, 1-based line numbers, and change type.

Domain model (`diff-parser/src/main/java/com/sono99/diffparser/impl/generic/model/`):

- `DiffedFile(repositoryPath, filePath, isCreatedNewInMergeRequest, isDeleted,
  isRenamed, oldFilePath, diffChunks, originalDiffFile)`
- `DiffChunk(sourceLineRange, targetLineRange, originalDelta)`
- `LineRange(startLineIndex, endLineIndex, originalGitHubChunk, changeType)` —
  0-based indices; `getStartLine()` / `getEndLine()` add 1. `changeType` ∈
  {`INSERT`, `DELETE`, `CHANGE`, `EQUAL`}.

**java-diff-utils 4.16 gotchas** (verify before trusting these):

- `UnifiedDiffReader.finalizeChunk()` tends to always produce a `ChangeDelta`,
  so `delta.getType()` can always be `CHANGE` — which may make the wrapper's
  INSERT/DELETE mapping dead code.
- `Chunk.getPosition()` is **0-based**.
- `Chunk.getChangePosition()` can be **null** → NPE risk in
  `LineRange.getChangedLineNumbers()`.

## Documentation & simplicity philosophy

- **"Baby simple."** Prefer the simplest correct code. Short methods, plain
  names, minimal cleverness. If it needs a comment to be understood, simplify
  it first.
- **Javadoc** on public classes/methods (`@param`, `@return`).
- **Numbered step comments** (`// (a)`, `// (b)`, …) for multi-step methods;
  plain comments for simple ones.
- Use **imports**, not fully-qualified names inline (unless a collision forces it).

## Hard rules — what NOT to do

- **Never commit `deleteMe*` files** — they are gitignored scratch.
- **`agent-metadata/` contents are gitignored scratch** (sub-agent artifacts).
  Only `agent-metadata/README.md` and its `.gitignore` are tracked. Do not
  commit anything else there.
- **Do not trust the older docs' claims** about Spring Boot version, module
  names, or Checkstyle behavior (see "Doc drift").
- Conventional commit messages (`feat` / `fix` / `docs` / `refactor`). No force
  pushes.

## Sub-agent workflow (`agent-metadata/`)

`agent-metadata/` is a scratch resource for helper sub-agents. A sub-agent mines
the git history for real commits where a `.java` file evolved state (a) → (b)
and drops `before.java` / `after.java` / `diff.patch` / `EXPECTED.md`
(its hypothesized parsed values) into `agent-metadata/challenges/<sha>-<slug>/`.
Sub-agents are **research-only**: they write only under `agent-metadata/`, run
read-only git, and never commit. The main agent then verifies their hypotheses
against the real parser — a mismatch is a real finding, not a test I wrote to
pass. See `agent-metadata/README.md`.

## Working agreements for agents

- Work on a `feature/sono99_*` branch.
- Verify with `mvn clean package` (or `mvn -pl <module> test` for speed) before
  declaring done.
- Keep changes small and focused; run `mvn spotless:apply` after editing.
- If you add a field to a model, it must be correctly populated — no voodoo.
- There are two clones on this machine: `~/dev/java/GitReviewer` (the **active**
  one) and `~/dev/mount/GitReviewer` (stale). Edit the `java/` one.

## Doc drift (older docs that are now stale — this file wins)

- `README.md` says "Spring Boot 3.x" → it is **4.2.0**.
- `README.md` module table says "diff-mapper-core" → the module is **diff-parser**.
- `README.md` and `.clinerules` say Checkstyle "fails the build on violations"
  → Checkstyle is **non-blocking** (`failOnViolation=false`); `mvn spotless:apply`
  is the formatter.
- `.clinerules` "Versioning" section describes the `api/` + `impl/{version}/`
  pattern. Current state: **java-parser keeps its V1 layer**; the **diff-parser
  V1 converter/DTO scratch is being removed** (immature boilerplate). Revisit
  API versioning only when a real consumer needs a stable contract.