---
name: security-check
description: Check endpoints for authorization and data exposure problems.
---
Scope: $ARGUMENTS (default: the current diff)
For each endpoint check:
1. Can user A read or change user B's data by changing an id?
2. Is the user taken from the token, not the request body?
3. Is the role and ownership or enrollment checked?
4. Does a public response expose paid or private fields?
5. Are passwords or tokens written to logs?
Report file, line, risk and fix. Do not edit code.