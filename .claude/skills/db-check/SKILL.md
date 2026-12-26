---
name: db-check
description: Check JPA and database code for performance and data consistency problems.
---
Scope: $ARGUMENTS (default: the current diff)
Check:
1. N+1: repository calls or lazy loading inside loops and streams.
2. Transactions: missing @Transactional on multi-step writes, or a transaction held during an external call.
3. Concurrency: check-then-insert without a unique constraint or lock.
4. Queries: unbounded lists, missing pagination, missing indexes on filtered or joined columns.
5. Integrity: deletes that can break foreign keys.
For each finding give file, line, why it matters and a fix.
Separate what you verified from what you only suspect. Do not edit code.