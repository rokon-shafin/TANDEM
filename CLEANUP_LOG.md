# Cleanup log

Moved historical reports to `docs/archive/` to keep the project root clear while preserving history:
- `AUDIT_REPORT.md` → `docs/archive/AUDIT_REPORT.md` — retained as historical implementation/audit documentation.
- `FINAL_REBUILD_AUDIT.md` → `docs/archive/FINAL_REBUILD_AUDIT.md` — retained as historical implementation/audit documentation.
- `IMPLEMENTATION_REPORT.md` → `docs/archive/IMPLEMENTATION_REPORT.md` — retained as historical implementation/audit documentation.
- `RESTRUCTURING_REPORT.md` → `docs/archive/RESTRUCTURING_REPORT.md` — retained as historical implementation/audit documentation.
- `TEST_REPORT.md` → `docs/archive/TEST_REPORT.md` — retained as historical implementation/audit documentation.
- `IMPLEMENTATION_CHECKLIST.md` → `docs/archive/IMPLEMENTATION_CHECKLIST.md` — retained as historical implementation/audit documentation.
- `PHASE_0_AUDIT.md` → `docs/archive/PHASE_0_AUDIT.md` — retained as historical implementation/audit documentation.
- `PHASE_1_SPECIFICATION.md` → `docs/archive/PHASE_1_SPECIFICATION.md` — retained as historical implementation/audit documentation.
- `PHASE_1_TECHNICAL_PLAN.md` → `docs/archive/PHASE_1_TECHNICAL_PLAN.md` — retained as historical implementation/audit documentation.
- `PHASE_1_MIGRATION_RECONCILIATION.md` → `docs/archive/PHASE_1_MIGRATION_RECONCILIATION.md` — retained as historical implementation/audit documentation.

Removed generated build outputs (`target/`, `logs/`, `android/build/`, `android/app/build/`, `android/.gradle/`) and `.DS_Store` files; these are reproducible. Removed `circuit-simulator.html` and `circuit-diagram.svg` as unrelated to TANDEM.
