# Test Run Rules

## Core Rule
After a change, run only the test classes that were created or updated for the feature. Do not run the full test suite unless the user asks for it.

---

## Detailed Guidelines

### 1. Find the tests of the feature
- Compare with the branch the feature started from, and include uncommitted files:
  ```bash
  git diff --name-only origin/dev -- src/test
  git ls-files --others --exclude-standard src/test
  ```
- Run the test classes from this list. Shared helpers and abstract base classes in it are not run themselves, and changing one is no reason to run every test that uses it.

### 2. Run them by name
```powershell
.\mvnw.cmd test "-Dtest=NotificationTest,NotificationBellTest"
```
- Add `ModulithStructureTest` after a cross-module or package change.
- Check Maven's own exit code, not only the filtered output.

### 3. Report what was run
- Name the test classes that ran and their result.
- State that the full suite was not run. If a changed base class or shared code could affect other tests, name them, so that the user can decide.
- Never tick a criterion such as "`.\mvnw.cmd test` passes" without a full run.
