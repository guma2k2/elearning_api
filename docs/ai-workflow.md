# AI-assisted workflow

How I use AI agents on this project. The AI proposes and drafts; I decide, verify and own the result.

## Steps for each feature

| Step | Who | Output | Gate to pass |
|---|---|---|---|
| 1. Spec | Me | `docs/specs/NNN-name.md` | Acceptance criteria are testable |
| 2. Plan | AI drafts, I challenge | File list and risks | I approve it before any code is written |
| 3. Tests | AI drafts, I review | Tests for each criterion | They fail for the expected reason |
| 4. Implement | AI, in small steps | Code | No changes outside the spec |
| 5. Verify | Me | `./mvnw test` | All tests pass |
| 6. Review | Fresh AI session, then me | Findings | I have read the whole diff |
| 7. Pull request | Me | Description | Says what I changed or rejected, and why |

Small fixes such as typos skip steps 1 and 2. Changes to money, permissions or data never do.

## Rules

- No secrets, production data or employer code goes into prompts.
- No new dependency without my approval.
- I do not merge code I cannot explain.
- A test is not deleted or weakened just to make the build pass.
- Project context for the agent lives in `CLAUDE.md`. I update it when the code changes.

## Prompts I reuse

**Plan**
> Read `docs/specs/NNN-name.md` and the related module. List the files to create or change, the risks, and any open questions. Do not write code.

**Tests**
> Write one test for each acceptance criterion, following the style of the existing tests. Do not write the implementation.

**Review**
> Review this diff against the spec. Look for missing ownership checks, race conditions, transaction problems and missing tests. Give the file and line for each finding.

## Log: where the AI was wrong

Add an entry only for something that really happened.

### YYYY-MM-DD: short title
- **Task:** spec number or PR link
- **AI suggested:**
- **Problem:**
- **How I found it:** test, review, running the app, reading docs
- **Fix:**
- **What I changed in the process:** new rule, test or prompt