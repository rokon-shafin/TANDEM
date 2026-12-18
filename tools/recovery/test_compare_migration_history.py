import csv
import tempfile
import unittest
from pathlib import Path

from compare_migration_history import ROOT, compare, local_migrations, read_history, sql_checksum, version_key


class MigrationComparisonTest(unittest.TestCase):
    def setUp(self):
        (ROOT / "target").mkdir(exist_ok=True)
        self.directory = tempfile.TemporaryDirectory(dir=ROOT / "target")
        self.root = Path(self.directory.name)
        self.addCleanup(self.directory.cleanup)
        (self.root / "V1__first_step.sql").write_bytes(b"\xef\xbb\xbfSELECT 1;\r\nSELECT 2;\r\n")
        (self.root / "V3__next_step.sql").write_text("SELECT 3;\n", encoding="utf-8")

    def history(self, rows):
        path = self.root / "history.csv"
        with path.open("w", newline="", encoding="utf-8") as output:
            writer = csv.writer(output)
            writer.writerow(["version", "description", "checksum", "success", "type"])
            writer.writerows(rows)
        return read_history(path)

    def test_matching_and_pending(self):
        checksum = sql_checksum(self.root / "V1__first_step.sql")
        history = self.history([("1.0", "first step", checksum, "t", "SQL")])
        self.assertEqual(compare(local_migrations(self.root), history), [("1.0", "MATCH"), ("3", "PENDING")])

    def test_line_endings_and_bom(self):
        other = self.root / "other.txt"
        other.write_bytes(b"SELECT 1;\nSELECT 2;")
        self.assertEqual(sql_checksum(other), sql_checksum(self.root / "V1__first_step.sql"))

    def test_conflicts_and_missing_versions(self):
        history = self.history([("1", "first step", 1, "true", "SQL"),
                                ("2", "unknown", 2, "true", "SQL"),
                                ("4", "failed", 4, "false", "SQL")])
        self.assertEqual([status for _, status in compare(local_migrations(self.root), history)],
                         ["CHECKSUM_MISMATCH", "MISSING_LOCAL", "LOCAL_ONLY_BELOW_APPLIED", "FAILED"])

    def test_description_and_non_sql_review(self):
        checksum = sql_checksum(self.root / "V1__first_step.sql")
        history = self.history([("1", "different", checksum, "true", "SQL"),
                                ("3", "next step", 3, "true", "JDBC")])
        self.assertEqual([status for _, status in compare(local_migrations(self.root), history)],
                         ["DESCRIPTION_MISMATCH", "REVIEW"])

    def test_duplicate_versions_are_rejected(self):
        with self.assertRaises(ValueError):
            self.history([("1", "a", 1, "true", "SQL"), ("1.0", "a", 1, "true", "SQL")])
        (self.root / "V1_0__duplicate.sql").write_text("SELECT 1;", encoding="utf-8")
        with self.assertRaises(ValueError):
            local_migrations(self.root)

    def test_empty_history_requires_review(self):
        with self.assertRaises(ValueError):
            self.history([])
        self.assertEqual(version_key("001_02_0"), (1, 2))


if __name__ == "__main__":
    unittest.main()
