# SMSS interim formats (SIM-011)

Where BoT, the bureaux or the FIU have not issued a format (OI-04, OI-12, OI-14), SMSS defines an interim format
and versions it here. The SMSS generator and the provider-sim validator use the **same** file, chosen by the
version identifier the document carries. Published by provider-sim (CC-005); consumers are compliance-reporting
(generator of the BoT returns and the CRB monthly file, importer of the CRB acceptance and rejection files) and aml
(generator of the STR).

| Format id | Version | Files | Open item | Generator | Validator |
|---|---|---|---|---|---|
| `smss-interim-bot-returns` | 1.0.0 | `bot-returns/1.0.0/bot-return.schema.json` (+ example) | OI-04 | compliance-reporting (FR-CMP-003, FR-CMP-014) | SIM-BOT |
| `smss-interim-crb-monthly-file` | 1.0.0 | `crb-monthly-file/1.0.0/crb-monthly-file.schema.json`, `crb-acceptance-file.schema.json`, `crb-rejection-file.schema.json` (+ examples) | OI-12 | compliance-reporting (FR-CMP-020 to 022) | SIM-CRB-A, SIM-CRB-B (they also write the acceptance and rejection files) |
| `smss-interim-str-goaml` | 1.0.0 | `str-goaml/1.0.0/str.xsd` (+ example) | OI-14 | aml (FR-CMP-053) | SIM-FIU |

## Version identifier

- Every document names its format and version: JSON documents carry `formatId` and `formatVersion` (and
  `documentType`); the STR carries the namespace `urn:smss:interim:str-goaml:<version>` and the root attribute
  `formatVersion`. Submission metadata repeats them (`providers/crb.yaml` `DataFileMetadata`, `providers/bot.yaml`
  `ReturnMetadata`, `providers/fiu.yaml` `ReportMetadata`).
- The directory is `<name>/<formatVersion>/`; a JSON Schema's `$id` is
  `https://smss.local/contracts/provider-sim/formats/<name>/<formatVersion>/<file>` (identifier only, never fetched).
- The generator writes the version it was built for and validates its output against that schema before
  submitting (FR-CMP-021). The simulator validates each document against the schema of the version the document
  declares; an unknown version is rejected (`UNSUPPORTED_FORMAT_VERSION`).
- `formatVersion` is semantic: a patch fixes wording, a minor version adds optional members, a major version
  removes, renames or retypes a member. A published version directory is never edited in a breaking way.

## Switching to an official format (OI-25)

When BoT, a bureau or the FIU issues its specification, it is published as a **new schema version** (a new
directory, e.g. `crb-monthly-file/2.0.0/`, or a new format id for an entirely different layout) through a
provider-sim contract change (CONTRACT-CHANGES.md), not as a code change. Generators switch by template and
configuration (FR-CMP-003: templates are data) and the simulator validator by loading the new schema; both keep the
old version until every consumer has adopted the new one. The live switch to real counterparties stays an
integration-hub binding change (OI-11, OI-12, OI-14 block only the live switch).

## Content notes

- BoT returns: the schema fixes the structure every return shares; sheet, line and column codes come from the
  versioned return template (FR-CMP-003), so a new BoT template needs no schema change. The human-readable pack
  (PDF + XLSX, FR-CMP-013) may accompany the submission but is not validated. `header.simulated` is always `true`
  (INT-007 watermark).
- CRB monthly file: the generator validates the whole document. SIM-CRB validates `$defs/envelope` for the file
  (failure rejects the whole file) and `$defs/record` per row (failure lists the row in the rejection file, §19.4:
  "monthly file row with an invalid identity field").
- STR: goAML-style element names (`rentity_id`, `t_from`, `t_to`, `transmode_code`) so the switch to the official
  goAML schema is template work. Synthetic data only.
