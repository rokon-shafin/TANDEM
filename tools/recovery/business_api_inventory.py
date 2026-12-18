#!/usr/bin/env python3
"""List business route declarations for source-level contract planning."""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ANDROID = ROOT / "android/app/src/main/java/com/tandem/mobile/data/TandemApi.kt"
CONTROLLERS = ROOT / "src/main/java/com/tandem/controller"
EXCLUDED = {"auth", "admin", "access", "settings", "profile", "system", "register", "login",
            "password", "permissions", "device-token"}
MAPPING = re.compile(r'@(Get|Post|Put|Patch|Delete|Request)Mapping(?:\(([^)]*)\))?')


def included(path):
    return not any(part.lower() in EXCLUDED for part in path.split("/") if part)


def backend_routes():
    routes = []
    for file in sorted(CONTROLLERS.glob("*Controller.java")):
        source = file.read_text()
        declaration = re.search(r"\bclass\s+\w+Controller\b", source)
        if not declaration:
            continue
        prefix_match = re.search(r'@RequestMapping\("([^"]*)"\)', source[:declaration.start()])
        prefix = prefix_match.group(1) if prefix_match else ""
        for mapping in MAPPING.finditer(source, declaration.end()):
            verb, args = mapping.groups()
            if verb == "Request":
                continue
            paths = re.findall(r'"([^"]*)"', args or "") or [""]
            for path in paths:
                full = (prefix.rstrip("/") + "/" + path.lstrip("/")).rstrip("/") or "/"
                if included(full):
                    line = source.count("\n", 0, mapping.start()) + 1
                    routes.append((verb.upper(), full, f"{file.relative_to(ROOT)}:{line}"))
    return routes


def android_routes():
    routes = []
    for line, source in enumerate(ANDROID.read_text().splitlines(), 1):
        match = re.search(r'@(GET|POST|PUT|PATCH|DELETE)\("([^"]+)"\)\s+suspend fun (\w+)\((.*)\):\s*(.+)', source)
        if not match:
            continue
        verb, path, name, inputs, response = match.groups()
        if included(path):
            routes.append((verb, "/" + path, name, inputs or "none", response, line))
    return routes


def normalized(path):
    return re.sub(r"\{[^}]+\}", "{}", path)


def main():
    backend = backend_routes()
    android = android_routes()
    print("# Business API contract inventory\n")
    print("Generated from the Android Retrofit declarations and Java MVC mapping annotations.")
    print("This is a source inventory. Authentication, administration and account settings require")
    print("separate authorized review. Runtime behavior and response compatibility remain unverified.\n")
    print("## Android business endpoints\n")
    print("| Method and URL | Android method | Request inputs | Expected response | Exact backend route |")
    print("|---|---|---|---|---|")
    for verb, path, name, inputs, response, line in android:
        matches = [ref for method, route, ref in backend
                   if method == verb and normalized(route) == normalized(path)]
        status = ", ".join(matches) if matches else "No matching MVC mapping"
        print(f"| {verb} `{path}` | `{name}` (line {line}) | `{inputs}` | `{response}` | {status} |")
    print("\n## Backend business MVC routes\n")
    print("| Method | URL | Source |")
    print("|---|---|---|")
    for verb, path, ref in sorted(backend, key=lambda item: (item[1], item[0])):
        print(f"| {verb} | `{path}` | `{ref}` |")
    print("\n## Interpretation\n")
    print("MVC routes commonly return HTML or redirects and bind form inputs. A similar")
    print("business name does not establish a matching JSON contract. Android expects")
    print("the listed response types. Study Notebook DTOs exist separately and are not")
    print("declared in the Retrofit interface. Their transport remains pending.")
    print("\nReproduce with `python3 tools/recovery/business_api_inventory.py`.")


if __name__ == "__main__":
    main()
