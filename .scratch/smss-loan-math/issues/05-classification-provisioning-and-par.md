# 05: Classification, provisioning and portfolio ratios (PAR)

**Requirements:** §15.5

**What to build:** loan-servicing (classification at month-end), finance (provisioning) and compliance-reporting (portfolio ratios) call the library to turn DPD into a loan class, a class into a required provision, and a set of loans into PAR(x). Class bands and provision rates come in as parameters from the rule engine. Released as a minor version with vectors.

**Blocked by:** #04 Days past due (DPD) with unpaid tolerance

**Status:** ready-for-agent

- [x] Class from DPD using caller-supplied bands: general loans per BR-LSV-006 (0–5 Current; 6–30 Especially Mentioned; 31–60 Substandard; 61–90 Doubtful; over 90 Loss) and housing loans per BR-LSV-008 (91–180 Substandard; 181–360 Doubtful; 361+ Loss) — band values from the rule engine with key + version, never hard-coded.
- [x] Open question: BR-LSV-008 leaves housing DPD 0–90 "per OI-03"; the library must not assume a class for that range until OI-03 is decided (accept it as a parameter and fail clearly if absent).
- [x] Required provision per loan = outstanding principal × class rate (BR-LSV-007 rates 1 %, 5 %, 25 %, 50 %, 100 % supplied as parameters); MFI total = sum over loans.
- [x] Restructured loans keep their class per FR-LSV-042 when the caller flags the loan as restructured with its held class.
- [x] Month-end freeze is the caller's responsibility; the API takes the as-of date and the documentation states the class is frozen at month-end by loan-servicing.
- [x] PAR(x) = outstanding principal of loans with DPD > x ÷ total outstanding principal, computed for x = 1, 30, 60, 90; total outstanding of zero returns a defined result rather than a division error.
- [ ] Open question: write-off ratio, portfolio yield, operating expense ratio and repayment rate are "defined in the report catalogue (section 20)" but no formula is given in the SPEC; do not implement them until the definitions are supplied.
  Not implemented (developer decision, OPEN-QUESTIONS): the SPEC gives no formula; documented as not provided in CHANGELOG 0.5.0 and public-api.md.
- [x] Golden vectors (e.g. TV-CLS-*, TV-PRV-*, TV-PAR-*) on band edges (5/6, 30/31, 60/61, 90/91; housing 90/91, 180/181, 360/361) are added to the JSON bundle.
- [x] 100 % branch coverage on this capability.
