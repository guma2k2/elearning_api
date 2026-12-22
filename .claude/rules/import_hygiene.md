# Import Hygiene & Prohibition of Inline FQCN Rule

## Core Rule
All Java code across the project MUST declare clean, explicit imports at the top of the file. Writing inline fully qualified class names (FQCN) in method signatures, parameter types, variable declarations, or instantiations is strictly prohibited.

---

## Detailed Guidelines

### 1. No Inline Fully Qualified Class Names
- **Bad**:
  ```java
  public CheckoutSessionResponse createCheckoutSession(
          Payment payment, 
          String customerEmail, 
          java.util.List<com.yas.system.payment.api.dto.CheckoutItemDto> items // BAD
  )
  ```
- **Good**:
  ```java
  import com.yas.system.payment.api.dto.CheckoutItemDto;
  import java.util.List;

  public CheckoutSessionResponse createCheckoutSession(
          Payment payment, 
          String customerEmail, 
          List<CheckoutItemDto> items
  )
  ```

### 2. No Wildcard Imports
- Explicitly import each required class instead of using wildcard imports (`import java.util.*;`).
- Keeps dependencies obvious and prevents accidental class name collisions across libraries.

### 3. Permitted Exceptions
Inline FQCN is ONLY allowed when:
1. Resolving direct class name collisions in the same file (e.g. `java.util.Date` vs `java.sql.Date`, or `org.springframework.security.access.AccessDeniedException` where another class in scope shares the simple name).
2. Required by Spring Security SpEL expressions (e.g. `@PreAuthorize("hasRole(T(com.yas.system.common.constant.RoleConstant).ROLE_ADMIN)")`).
