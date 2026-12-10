# agent-metadata

This folder is a **scratch resource for sub-agent work**. It holds the
artifacts that helper agents produce while researching — fixture dumps,
hypotheses, mission notes, and similar working material.

## What lives here

- `challenges/` — one folder per real-commit challenge a sub-agent mined from
  the git history. Each challenge folder holds the *before* file, the *after*
  file, the `git diff` patch, and an `EXPECTED.md` with the sub-agent's
  hypothesized parsed values (diff chunks, line ranges, change types, etc.).
- Other research notes / dumps as needed.

## Rules

1. **Contents are NOT committed.** Everything in this folder is ignored by git
   except this `README.md` and the `.gitignore` that documents it. These are
   ephemeral working artifacts, not production code.
2. **Sub-agents are research-only.** An agent working here may read the source
   and run read-only git commands (`git show`, `git log`, `git diff`), but it
   must **never** edit source, tests, or poms, and must **never** run `git add`
   or `git commit`. It only writes artifacts into this folder.
3. **The main agent owns the structure.** This folder layout (and the
   `.gitignore`) is maintained by the main agent so sub-agents have a consistent
   place to drop their work without colliding with each other or with source.

## Why

The diff-parser needs rigorous acceptance tests built from *real* commits where
a Java file evolved from state (a) to state (b). Rather than hand-crafting fake
diffs, a sub-agent mines the real history, drops the before/after/diff plus its
best-guess expected values here, and the main agent verifies those guesses
against the actual parser. The sub-agent has no skin in the game, so its guesses
are honest hypotheses — any mismatch is a real finding, not a failed test I
wrote to pass.