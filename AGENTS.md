# AGENT.md - AI Agent Guidelines & Project Handbook

This document provides essential guidelines, architectural principles, directory structures, and standards for AI coding agents working on `elearning_api`.

---

## Tech Stack

- **Language**: Java 25
- **Core Framework**: Spring Boot 4.2.1 | **Modular Architecture**: Spring Modulith 2.2.0
- **Database & Persistence**: PostgreSQL (Spring Data JPA & Hibernate), Redis (refresh tokens, email OTPs, password reset tokens, idempotency)
- **Security & Auth**: Stateless JWT (`jjwt 0.12.6`), OAuth2 Client (Google)
- **Build Tool**: Apache Maven with Maven Wrapper (`./mvnw`, `mvnw.cmd`)

---

## Project Structure

The project follows a **Modular Monolith** architecture powered by **Spring Modulith**. Each business domain (`identity`, `course`, `classroom`, `learning`, `order`, `payment`, `review`, `discussion`, `media`, `notification`, `analytics`, `composition`) encapsulates its own `controller/`, `service/` (and optional `api/` public contracts), and `internal/` (`dto/`, `entity/`, `enumeration/`, `helper/`, `validator/`, `repository/`, `service/impl/`, `specification/`, `constant/`). Shared infrastructure lives under `common/` (`config/`, `constant/`, `entity/`, `enumeration/`, `exception/`, `response/`, `security/`, `util/`, `validation/`).

---

## Conventions & Architectural Standards

### 1. Layered Architecture within Modules
- **Controller Layer** (`com.backend.elearning.<module>.controller`): Thin REST controllers for HTTP routing, request binding, and delegating to services. Never put business logic, queries, or DB operations in controllers. Always return `ApiResponse<T>` or `ApiResponse<PageResponse<T>>`.
- **Service Layer** (`service/` + `internal/service/impl/`): Holds business transactions and orchestration. Mark mutating methods with `@Transactional` and read-only queries with `@Transactional(readOnly = true)`.
- **Helper & Validator Layers** (`internal/helper/`, `internal/validator/`): Dedicated `@Component` beans for entity mapping, state mutation, and domain validation.
- **Repository Layer** (`internal/repository/`): Spring Data JPA repositories extending `JpaRepository` and `JpaSpecificationExecutor`.

### 2. Exception Handling Rules
- **Always throw `ApplicationException`** with an `ErrorCode` constant (never generic `RuntimeException`, `IllegalArgumentException`, or ad-hoc exceptions):
  ```java
  throw new ApplicationException(ErrorCode.PRODUCT_NOT_FOUND);
  throw new ApplicationException(ErrorCode.FILE_TOO_LARGE, "10MB");
  ```
- **Never return `null`** for entities or collections: use `.orElseThrow(() -> new ApplicationException(ErrorCode.<CODE>))` or return `Collections.emptyList()` / `List.of()`.
- **Never catch `Exception` silently**: Never catch exceptions unless re-throwing or converting to `ApplicationException`.
- **Centralized Handling**: Managed in `GlobalExceptionHandler` (`@RestControllerAdvice`) for `ApplicationException`, `MethodArgumentNotValidException`, `BadCredentialsException`, and `MaxUploadSizeExceededException`.

### 3. API Response Standards
All REST endpoints must return a unified envelope:
- **Success**: `ApiResponse.success(data)` (HTTP 200, status `"200"`) or `ApiResponse.successWithNoContent()` (status `"204"`).
- **Pagination**: `ApiResponse.success(PageResponse<T>)` (`pageNumber`, `pageSize`, `totalPages`, `totalElements`, `content`).
- **Error**: Managed exclusively by `GlobalExceptionHandler` via `ApiResponse.error(errorCode, errorMessage)`.

### 4. DTO & Entity Guidelines
- **DTOs**: Always use Java `record` for request/response DTOs. Never expose JPA entities directly in controller parameters or return types. Apply `jakarta.validation.constraints` (`@NotNull`, `@NotBlank`, `@Size`, etc.) on request records.
- **Entities**: Extend `AbstractAuditEntity` or `BaseEntity`. Use Lombok `@Getter`, `@Setter`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor` judiciously. Never use `@Data` or `@EqualsAndHashCode` on JPA entities (prevents circular references and Hibernate proxy issues).

### 5. Dependency Injection & Code Style
- Always use immutable constructor injection via Lombok (no `@Autowired` on fields):
  ```java
  @Service
  @RequiredArgsConstructor
  @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
  public class ExampleServiceImpl implements ExampleService {
      ExampleRepository exampleRepository;
      ExampleHelper exampleHelper;
  }
  ```

### 6. Constants & Magic Values Management
- **Always use constants instead of hardcoding or magic numbers** (webhook topics, HTTP headers, metadata keys, multipliers, default fallbacks).
- Centralize into `final` classes with private constructors (`@NoArgsConstructor(access = AccessLevel.PRIVATE)`) inside `<module>/internal/constant/` (e.g., `PaymentConstant`) or `common/constant/AppConstant.java`, grouping subcategories as static nested `final` classes (e.g., `PaymentConstant.WebhookTopic`).

### 7. JSON Serialization & Naming Convention (`snake_case`)
- **All request and response JSON properties MUST use `snake_case`** (`spring.jackson.property-naming-strategy: SNAKE_CASE`).
- Java `record`/DTO fields use standard `camelCase` (`productVariantId`, `pageNumber`); Jackson serializes/deserializes them as `snake_case`. Never override with `@JsonProperty("camelCase")`.
- Always write JSON payloads in `snake_case` in docs, Postman collections, and tests. See [api_naming_convention.md](.agents/rules/api_naming_convention.md).

### 8. Import Hygiene & Prohibition of Inline FQCN
- **Always declare explicit imports at the top of the file**; never write inline fully qualified class names (e.g., `java.util.List<com.backend.elearning...>`) or wildcard imports (`import java.util.*;`).
- **Single Allowed Exception**: Resolving unavoidable class name collisions in the same file (e.g., `java.util.Date` vs `java.sql.Date`) or Spring Security SpEL `T(fully.qualified.ClassName)`. See [import_hygiene.md](.agents/rules/import_hygiene.md).

### 9. Anti-Pattern Prevention
Keep changes minimal, intentional, and free of speculative complexity (see [anti_patterns.md](.agents/rules/anti_patterns.md)):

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

### 10. Spring Boot 4, Spring Modulith 2 & Java 25 Standards
Write idiomatic Java 25 and Spring Boot 4 / Spring Modulith 2 code (see [spring_boot_4_java_25.md](.agents/rules/spring_boot_4_java_25.md)):
- **Boot 4 / Framework 7**: Use `@MockitoBean` / `@MockitoSpyBean` (never `@MockBean`), Boot 4 modular test autoconfigure packages, `RestClient` / `@HttpExchange`, and JSpecify `org.jspecify.annotations.Nullable`.
- **Java 25**: Prefer `record`, pattern-matching `switch`, `sealed` hierarchies, unnamed `_` bindings, text blocks `"""`, and avoid `synchronized` around blocking I/O.
- **Spring Modulith 2**: Expose cross-module contracts only via `service/` or `api/` (`@NamedInterface`); never import another module's `internal/`.
- **JPA & Transactions**: Never hold `@Transactional` across external HTTP calls (Stripe, Cloudinary, OAuth2); use `FetchType.LAZY` + `@EntityGraph` / `JOIN FETCH`.

---

## SOLID Principles & Design Patterns

- **SRP**: Controllers route HTTP; Services orchestrate transactions; Helpers map/mutate; Repositories query DB; DTOs are immutable `record` containers.
- **OCP & LSP**: Program to focused interfaces (`UploadService` with `LocalStorageServiceImpl` / `CloudinaryStorageServiceImpl` via `@ConditionalOnProperty`) and compose dynamic queries with JPA `Specification<T>`.
- **ISP & DIP**: Split third-party integrations into cohesive interfaces (`GoogleOauthService`, `FacebookOauthService`, `GithubOauthService`) and inject abstractions via constructor injection.
- **Patterns in use**: Strategy (`UploadService`, OAuth2 handlers), Builder (`@Builder` on entities), Static Factory (`ApiResponse.success(...)`, `*.fromModel(...)`), Specification (`catalog/internal/specification/`), Helper/Mapper (`*Helper`), Domain Events (`ApplicationEventPublisher` + `@EventListener`/`@Async`), and Centralized Exception Envelope (`GlobalExceptionHandler`).

---

## Scripts & Commands

Always use the Maven Wrapper (`./mvnw` on Unix/macOS or `.\mvnw.cmd` on Windows):
- Compile: `./mvnw clean compile`
- Package: `./mvnw clean package -DskipTests`
- Run locally: `./mvnw spring-boot:run` (or `-Dspring-boot.run.profiles=dev`)
- Test: `./mvnw test`

---

## Post-Implementation Verification

Before finishing any code change:
1. Review `git diff` against all rules above and [anti_patterns.md](.agents/rules/anti_patterns.md), [api_naming_convention.md](.agents/rules/api_naming_convention.md), [import_hygiene.md](.agents/rules/import_hygiene.md), and [spring_boot_4_java_25.md](.agents/rules/spring_boot_4_java_25.md).
2. Fix any violations surfaced by the `.agents/hooks.json` `Stop` rule-checker hook.
3. Run `.\mvnw.cmd test` to verify unit tests and `ModulithStructureTest`.

---

## Do's & Don'ts

### ✅ DO
- Follow SOLID principles across Controller, Service, Helper, and Repository layers.
- Throw `ApplicationException(ErrorCode.<CODE>)` on business/validation/lookup failures.
- Use Java `record` for all DTOs and `ApiResponse<T>` / `ApiResponse<PageResponse<T>>` for all REST responses.
- Use `@RequiredArgsConstructor` + `@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)` for DI.
- Mark read-only queries `@Transactional(readOnly = true)` and keep module internals in `internal/`.
- Use Domain Events (`ApplicationEventPublisher`), JPA Specifications, and centralized constants.
- Use `snake_case` in all JSON payloads/docs and explicit top-of-file imports.

### ❌ DON'T
- Never put business logic, SQL, or email dispatch in controllers; never expose JPA entities in endpoints.
- Never throw `RuntimeException`, `IllegalArgumentException`, or `NullPointerException`; never return `null` for entities/collections.
- Never catch exceptions silently or catch `ApplicationException` only to rethrow it.
- Never use `@Autowired` on fields, `@Data`/`@EqualsAndHashCode` on `@Entity` classes, wildcard imports, or inline FQCNs.
- Never use `camelCase` JSON keys or `@JsonProperty("camelCase")`.
- Never hardcode magic values, secrets, or credentials, or add `pom.xml` dependencies without explicit user confirmation.
