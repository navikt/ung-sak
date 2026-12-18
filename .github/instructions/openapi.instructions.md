---
applyTo: "web/src/main/java/no/nav/ung/sak/web/**/*"
---

# OpenAPI instructions

## Annotations
- response type should come from return type of endpoint method (use useReturnTypeSchema = true if a response type annotation is needed). Do not add unneccessary annotations when default behaviour without annotation is enough.

## Return types
Use Optional for singular response type when response might be null/empty (and it is not an error for it to be null/empty).

## Testing
Do not add tests that only verifies that the openapi specification becomes what's expected based on hardcoded annotations/typing.
