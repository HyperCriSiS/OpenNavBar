# Branching workflow

## Long-lived branches

`main` is the single long-lived product and integration branch.

Do not create permanent `dev`, `staging`, module, subsystem, or feature branches. Existing legacy branches may remain temporarily while their work is verified or integrated, but new work must not be based on them.

Temporary `release/*` branches are allowed only when a release needs isolated stabilization. `hotfix/*` branches are short-lived and merge back into `main`.

## Change branches

Create one short-lived branch for one logical change / pull request:

- `feature/<name>` — new functionality
- `fix/<name>` — bug fixes
- `refactor/<name>` — structural changes without a feature goal
- `test/<name>` — test infrastructure or substantial test work
- `docs/<name>` — documentation and roadmap-only work
- `chore/<name>` — CI, dependencies, build and maintenance
- `hotfix/<name>` — urgent production fixes
- `release/<version>` — temporary release stabilization only

Branch from the current `main`, keep the scope cohesive, merge back into `main`, then delete the branch.

Stacked pull requests are acceptable when one unfinished change genuinely depends on another. They are temporary dependency chains, not permanent module branches.

## Roadmap

The authoritative roadmap must live on `main`. Feature branches may update it as part of their pull request, but a roadmap that exists only on a long-lived side branch is not authoritative.

## Repository hygiene

- Prefer one logical change per pull request.
- Do not mix unrelated fixes, UI changes, dependency work and features in the same branch.
- Delete merged or superseded branches once they are no longer needed.
- Use Git tags for released versions instead of keeping permanent release branches.
