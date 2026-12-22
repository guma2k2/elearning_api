# Anti-Pattern Prevention Rules

## Core Rule
All code changes MUST remain minimal, intentional, and strictly scoped to actual requirements. Avoid speculative logic, unnecessary abstractions, redundant checks, and unrequested refactoring.

---

## Quick Reference

| Anti-pattern | Control Rule |
| --- | --- |
| **Speculative fallback** | Do not handle scenarios without existing requirements. |
| **Over-abstraction** | Do not create abstractions for a single simple use case. |
| **Defensive programming everywhere** | Validate only at system boundaries. |
| **Duplicate utilities** | Search the codebase before creating a new utility. |
| **Excessive comments** | Comment only on non-obvious logic. |
| **Unnecessary try-catch** | Do not catch exceptions unless you can handle them meaningfully. |
| **Scope creep** | Do not refactor outside the scope of the current task. |
| **Premature optimization** | Do not optimize for problems that do not yet exist. |

---

## Detailed Guidelines

### 1. Speculative fallback
- **Do not handle scenarios without existing requirements.**
- Avoid adding fallback branches, default values, or feature flags for hypothetical future states or edge cases that are not part of the specification.
- Fail fast with a clear `ApplicationException(ErrorCode.<CODE>)` rather than silently falling back to unrequested behavior.

### 2. Over-abstraction
- **Do not create abstractions for a single simple use case.**
- Do not introduce extra wrapper classes, generic base hierarchies, or strategy/factory layers for one-off logic.
- Keep abstractions aligned with actual variation (for example, `UploadService` having multiple storage implementations) rather than speculative extensibility.

### 3. Defensive programming everywhere
- **Validate only at system boundaries.**
- Enforce input validation at REST controller/DTO boundaries (via `jakarta.validation.constraints`), external webhooks, and third-party API integrations.
- Do not re-validate already-sanitized parameters or add redundant null checks inside trusted internal helpers and private methods.

### 4. Duplicate utilities
- **Search the codebase before creating a new utility.**
- Check `common/util/`, `common/constant/`, `common/validation/`, and the module's `internal/helper/` before writing any new helper or utility method.
- Reuse existing project utilities (such as `StringUtils`, `RandomUtil`, `CookieUtil`) instead of reimplementing them.

### 5. Excessive comments
- **Comment only on non-obvious logic.**
- Do not write comments that restate what the code already expresses clearly.
- Explain *why* a non-obvious constraint, workaround, or invariant exists—not *what* a straightforward line or method does.

### 6. Unnecessary try-catch
- **Do not catch exceptions unless you can handle them meaningfully.**
- Let `ApplicationException` and framework exceptions propagate to `GlobalExceptionHandler` instead of wrapping calls in redundant `try-catch` blocks.
- Only catch an exception when you can recover, add domain context by converting to `ApplicationException`, or perform required cleanup.

### 7. Scope creep
- **Do not refactor outside the scope of the current task.**
- Touch only the files and symbols required to complete the requested change.
- Leave unrelated code, formatting, and existing comments/docstrings untouched unless explicitly asked.

### 8. Premature optimization
- **Do not optimize for problems that do not yet exist.**
- Prefer simple, readable, idiomatic Spring Boot and JPA code over complex caching, manual batching, or micro-optimizations without a measured bottleneck or explicit requirement.
