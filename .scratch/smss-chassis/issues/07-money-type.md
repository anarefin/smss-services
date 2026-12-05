# 07: Money type (BigDecimal, NUMERIC(18,2), TZS)

**Requirements:** None in SPEC.md (§17.1, §21.4 as amended by D-28 / D-32)

**What to build:** A Money value type services use in entities, DTOs and services: BigDecimal with scale 2, TZS currency, JPA mapping to NUMERIC(18,2), JSON as a two-decimal string, and explicit rounding modes so no service ever needs double or float.

**Blocked by:** #01 First published chassis artifact (0.1.0) with the public API surface and contract registry skeleton

**Status:** ready-for-agent

- [ ] Construction from double or float is impossible.
- [ ] Arithmetic requires an explicit rounding mode where scale could change.
- [ ] Persists to and reads from NUMERIC(18,2) unchanged; overflow is rejected.
- [ ] JSON round-trip uses strings such as "184600.00".
- [ ] 100 % branch coverage on the type.
