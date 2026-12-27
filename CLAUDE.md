# AI Agent Guidelines

`elearning_api` is a Spring Modulith modular monolith: Java 25, Spring Boot 4, PostgreSQL, Redis. Detailed rules load from `.claude/rules/`: anti-patterns, snake_case JSON, import hygiene, test runs, and Spring Boot 4 / Modulith 2 / Java 25.

## Layers within a module
- **`controller/`**: thin HTTP routing only. Never put business logic, queries, SQL, DB operations or email dispatch here. Always return `ApiResponse<T>` or `ApiResponse<PageResponse<T>>`.
- **`service/`, `internal/`**: business logic. Mark mutating methods `@Transactional` and read-only queries `@Transactional(readOnly = true)`.
- **`api/`**: events and DTOs shared with other modules. Keep module internals in `internal/`.

## Exceptions
- Always throw `ApplicationException` with an `ErrorCode` constant, never `RuntimeException`, `IllegalArgumentException`, `NullPointerException` or ad-hoc exceptions.
- Never return `null` for entities or collections: use `.orElseThrow(() -> new ApplicationException(ErrorCode.<CODE>))` or `List.of()`.
- Never catch exceptions silently, and never catch `ApplicationException` only to rethrow it. Catch only to convert or rethrow.
- `GlobalExceptionHandler` alone builds error responses, via `ApiResponse.error(errorCode, errorMessage)`.

## Responses, DTOs and entities
- Success is `ApiResponse.success(data)` (status `"200"`) or `ApiResponse.successWithNoContent()` (status `"204"`).
- DTOs are Java `record`s, with `jakarta.validation.constraints` on requests. Never expose JPA entities in controller parameters or return types.
- Entities extend `AbstractAuditEntity`. Never use `@Data` or `@EqualsAndHashCode` on them (circular references, Hibernate proxy issues).

## Code style
- Constructor injection only, never `@Autowired` on fields: `@RequiredArgsConstructor` with `@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)`.
- Never hardcode magic values, secrets or credentials. Put constants in `final` classes with private constructors, in the module's `internal/` or `common/constant/`, grouped in static nested classes.
- Never add `pom.xml` dependencies without explicit user confirmation.

## Before finishing a code change
1. Review `git diff` against these rules and `.claude/rules/`, and fix violations.
2. Run only the tests created or updated for the feature, as described in `.claude/rules/testing.md`. Run the full suite only when the user asks.
