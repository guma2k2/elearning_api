# Spring Boot 4, Spring Modulith 2 & Java 25 Standards

## Core Rule
Write idiomatic **Java 25** and **Spring Boot 4.0 / Spring Framework 7 / Spring Modulith 2.0** code. Avoid deprecated Spring Boot 3 patterns, respect module boundaries, and keep JPA transactions short and N+1-free.

---

## 1. Spring Boot 4.0 & Spring Framework 7 APIs
- **Test mocks**: Use `@MockitoBean` and `@MockitoSpyBean` (`org.springframework.test.context.bean.override.mockito.*`), never removed `@MockBean` / `@SpyBean`.
- **Modular test autoconfigure**: Use Spring Boot 4 modular packages (e.g. `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`), not legacy Boot 3 `org.springframework.boot.test.autoconfigure.web.servlet.*`.
- **HTTP clients**: Prefer `RestClient` or `@HttpExchange` interfaces over legacy `RestTemplate`.
- **Nullability**: Use JSpecify (`org.jspecify.annotations.Nullable`, `@NullMarked`) rather than deprecated `org.springframework.lang.Nullable`.

---

## 2. Java 25 Idioms
- **Data carriers**: Use `record` for all DTOs, value objects, and event payloads.
- **Pattern matching**: Prefer `switch` expressions with type/record patterns and guarded `when` clauses over chained `instanceof` + casts.
- **Closed hierarchies**: Use `sealed interface` / `sealed class` with `permits` for closed domain results or state machines.
- **Unnamed variables**: Use `_` for intentionally unused lambda parameters, `catch` variables, or pattern components.
- **Text blocks**: Use `"""` for multi-line JPQL/SQL queries instead of string concatenation.
- **Virtual-thread safety**: Never use `synchronized` blocks around blocking I/O or external calls (prefer `ReentrantLock` if locking is required).

---

## 3. Spring Modulith 2.0 Boundaries
- **Public contracts only**: Cross-module calls must go through `<module>/service/` or `<module>/api/` (with `package-info.java` / `@NamedInterface`).
- **No internal leakage**: Never import another module's `internal/` package (enforced by `ModulithStructureTest`).
- **Domain events**: Publish immutable event records via `ApplicationEventPublisher`; handle async side effects with `@EventListener` + `@Async` or transactional `@ApplicationModuleListener` where persistence-coupled delivery is required.

---

## 4. JPA & Transaction Hygiene
- **Keep `@Transactional` short**: Never hold a DB transaction open across external network/HTTP calls (Stripe, Cloudinary, OAuth2, SMTP). Perform external I/O outside `@Transactional` or via async domain events.
- **Fetch strategy**: Always use `FetchType.LAZY` on `@ManyToOne` and `@OneToOne` associations.
- **Prevent N+1 queries**: Use `@EntityGraph`, `JOIN FETCH`, or batch/projection queries (`*Projection`) for list and detail reads.

---

## 5. Testing Standards
- **Unit tests**: Use `@ExtendWith(MockitoExtension.class)`, AssertJ (`assertThat`, `assertThatThrownBy`), and `@Nested` / `@DisplayName` for clear grouping.
- **Integration tests**: Use Testcontainers (`@SpringBootTest` + Docker) for repository/end-to-end verification.
- **Architecture check**: Always run `ModulithStructureTest` (via `.\mvnw.cmd test "-Dtest=ModulithStructureTest"`) after any cross-module or package change.
