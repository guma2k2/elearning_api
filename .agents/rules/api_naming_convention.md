# API Naming Conventions - snake_case Rule

## Core Rule
All REST API request bodies, response payloads, JSON schemas, documentation examples, and client integration contracts MUST strictly use **`snake_case`**.

## Rationale & Configuration
- Spring Boot Jackson configuration globally enforces snake_case via:
  ```yaml
  spring:
    jackson:
      property-naming-strategy: SNAKE_CASE
  ```
- OpenAPI / Swagger is configured with:
  ```java
  propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
  ```

## Mandatory Requirements
1. **Response Payloads**: All fields returned in JSON envelopes must be formatted as `snake_case` (e.g., `page_number`, `page_size`, `total_pages`, `total_elements`, `product_variant_id`, `created_at`, `updated_at`).
2. **Request Payloads**: All JSON request bodies accepted by endpoints must use `snake_case` (e.g., `product_variant_id`, `quantity_change`, `physical_count`, `reference_id`).
3. **Documentation & Guides**: When writing Markdown documentation, API integration guides, Postman collections, or test JSON mocks, **NEVER** use `camelCase` for JSON keys. Always write exact `snake_case` JSON.
4. **DTOs in Java**: Java record fields are defined in standard Java camelCase (e.g. `Long productVariantId`, `int pageNumber`), but Jackson automatically converts them to `snake_case` (`product_variant_id`, `page_number`) during serialization and deserialization. Do NOT override with `@JsonProperty("camelCase")`.
