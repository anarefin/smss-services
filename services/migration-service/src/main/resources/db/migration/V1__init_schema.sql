-- migration-service: baseline. Flyway creates schema `migration_service` (D-29).
-- Every table added later: mfi_id NOT NULL, RLS policy and FORCE ROW LEVEL SECURITY (FR-PLT-011).
SELECT 1;
