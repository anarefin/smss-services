# 11: Return validation with drill-down and review

**Requirements:** FR-CMP-012

**What to build:** After generation, the service runs the template's validation rules (totals, cross-sheet checks, tie-out to trial balance and to the portfolio report) and moves the return to `validated` or `validation_failed`, listing each failure with drill-down to the source records. A preparer reviews a validated return and moves it to `reviewed`.

**Blocked by:** #10 Data-driven return templates and return generation

**Status:** ready-for-agent

- [ ] FR-CMP-012: totals, cross-sheet and tie-out rules (trial balance and portfolio report at the same cutoff) run on every generated return
- [ ] FR-CMP-012: any failure moves the return to `validation_failed` with a failure list; each failure links to the reporting-store source records behind the line
- [ ] Regenerating after a fix returns it to `generated` and revalidates; a clean run moves it to `validated`
- [ ] Review moves `validated` → `reviewed` (Idempotency-Key required; audit record); reviewing a non-validated return fails with problem+json and a stable code
- [ ] Validation results table has `mfi_id`, RLS and an RLS test
- [ ] Tests named after FR-CMP-012
