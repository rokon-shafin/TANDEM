#!/usr/bin/env python3
"""Compare a sanitized Flyway history CSV with local versioned SQL migrations."""
import argparse
import csv
import re
import sys
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
NAME = re.compile(r"^V([0-9]+(?:[._][0-9]+)*)__([^/]+)\.sql$")


def version_key(value):
    if not re.fullmatch(r"[0-9]+(?:[._][0-9]+)*", value):
        raise ValueError(f"Unsupported version {value!r}")
    parts = [int(part) for part in re.split(r"[._]", value)]
    while len(parts) > 1 and parts[-1] == 0:
        parts.pop()
    return tuple(parts)


def sql_checksum(path):
    # Flyway reads SQL as lines, strips the initial BOM and feeds no separators.
    checksum = 0
    with path.open(encoding="utf-8-sig", newline=None) as source:
        for line in source:
            checksum = zlib.crc32(line.removesuffix("\n").encode("utf-8"), checksum)
    return checksum if checksum < 2**31 else checksum - 2**32


def local_migrations(directory):
    migrations = {}
    for path in sorted(directory.glob("*.sql")):
        match = NAME.fullmatch(path.name)
        if not match:
            raise ValueError(f"Unsupported SQL migration filename {path.name}")
        version = version_key(match[1])
        if version in migrations:
            raise ValueError(f"Duplicate local version {match[1]}")
        migrations[version] = (match[1], match[2].replace("_", " "), sql_checksum(path))
    if not migrations:
        raise ValueError("No versioned SQL migrations found")
    return migrations


def read_history(path):
    history = {}
    with path.open(encoding="utf-8-sig", newline="") as source:
        reader = csv.DictReader(source)
        if not {"version", "description", "checksum", "success", "type"} <= set(reader.fieldnames or []):
            raise ValueError("CSV requires version,description,checksum,success,type columns")
        for row in reader:
            version = (row["version"] or "").strip()
            if not version:
                raise ValueError("History contains an unversioned entry requiring manual review")
            key = version_key(version)
            if key in history:
                raise ValueError(f"Duplicate history version {version}")
            success = (row["success"] or "").strip().lower()
            if success not in ("true", "false", "t", "f", "1", "0"):
                raise ValueError(f"Invalid success flag for version {version}")
            raw = (row["checksum"] or "").strip()
            checksum = int(raw) if raw else None
            history[key] = (version, row["description"] or "", checksum,
                            success in ("true", "t", "1"), (row["type"] or "").strip().upper())
    if not history:
        raise ValueError("Empty history requires separate confirmation of database identity and emptiness")
    return history


def compare(local, history):
    results = []
    highest = max(history)
    for key in sorted(set(local) | set(history)):
        if key not in history:
            version = local[key][0]
            status = "LOCAL_ONLY_BELOW_APPLIED" if key < highest else "PENDING"
        elif not history[key][3]:
            version, status = history[key][0], "FAILED"
        elif history[key][4] != "SQL" or history[key][2] is None:
            version, status = history[key][0], "REVIEW"
        elif key not in local:
            version, status = history[key][0], "MISSING_LOCAL"
        else:
            version, description, checksum, _, _ = history[key]
            if checksum != local[key][2]:
                status = "CHECKSUM_MISMATCH"
            elif description != local[key][1]:
                status = "DESCRIPTION_MISMATCH"
            else:
                status = "MATCH"
        results.append((version, status))
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("history", type=Path, help="Sanitized CSV export")
    parser.add_argument("--migrations", type=Path, default=ROOT / "src/main/resources/db/migration")
    args = parser.parse_args()
    try:
        results = compare(local_migrations(args.migrations), read_history(args.history))
    except (OSError, ValueError, UnicodeError, csv.Error) as error:
        print(f"Comparison unavailable: {error}", file=sys.stderr)
        return 2
    for version, status in results:
        print(f"V{version}\t{status}")
    print("File-level comparison only. Schema and data compatibility remain unverified.")
    return int(any(status not in ("MATCH", "PENDING") for _, status in results))


if __name__ == "__main__":
    sys.exit(main())
