#!/usr/bin/env python3
"""Diff the running app's generated OpenAPI (/v3/api-docs) against the contract docs/openapi.yaml.

Checks, per operation (HTTP method + path):
  * the operation exists on both sides (paths are compared relative to the /api/v1 base path,
    path-variable names are ignored: /books/{id} == /books/{bookId});
  * the success (2xx) response codes are the same;
  * the declared path/query parameter names (reported as warnings only).

Usage:
  python3 scripts/check-spec-conformance.py [--api-docs URL_OR_FILE] [--spec docs/openapi.yaml]

Defaults: --api-docs http://localhost:8080/v3/api-docs, --spec <repo>/docs/openapi.yaml.
Exit code 0 when no errors were found, 1 on mismatches, 2 when an input cannot be read.
Only the standard library and PyYAML are used.
"""
import argparse
import json
import os
import re
import sys
import urllib.request

import yaml

METHODS = ("get", "post", "put", "patch", "delete")
BASE_PATH = "/api/v1"
HERE = os.path.dirname(os.path.abspath(__file__))
DEFAULT_SPEC = os.path.normpath(os.path.join(HERE, "..", "..", "docs", "openapi.yaml"))


def load_generated(source):
    if re.match(r"^https?://", source):
        with urllib.request.urlopen(source, timeout=30) as resp:
            return json.loads(resp.read().decode("utf-8"))
    with open(source, encoding="utf-8") as fh:
        return json.load(fh)


def load_spec(path):
    with open(path, encoding="utf-8") as fh:
        return yaml.safe_load(fh)


def norm_path(path, strip_base):
    if strip_base and path.startswith(BASE_PATH):
        path = path[len(BASE_PATH):] or "/"
    return re.sub(r"\{[^}]+\}", "{}", path.rstrip("/") or "/")


def resolve(doc, obj):
    """Resolves a local $ref (#/components/...)."""
    while isinstance(obj, dict) and "$ref" in obj:
        node = doc
        for part in obj["$ref"].lstrip("#/").split("/"):
            node = node[part]
        obj = node
    return obj


def operations(doc, strip_base):
    ops = {}
    for raw_path, item in (doc.get("paths") or {}).items():
        shared_params = item.get("parameters", [])
        for method in METHODS:
            op = item.get(method)
            if op is None:
                continue
            params = set()
            for p in shared_params + op.get("parameters", []):
                p = resolve(doc, p)
                if p.get("in") in ("path", "query"):
                    params.add((p["in"], p["name"] if p["in"] == "query" else "{}"))
            codes = {str(c) for c in (op.get("responses") or {}).keys()}
            ops[(method.upper(), norm_path(raw_path, strip_base))] = {
                "path": raw_path,
                "success": {c for c in codes if c.startswith("2")},
                "codes": codes,
                "params": params,
            }
    return ops


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--api-docs", default="http://localhost:8080/v3/api-docs")
    parser.add_argument("--spec", default=DEFAULT_SPEC)
    args = parser.parse_args()

    try:
        generated = load_generated(args.api_docs)
        spec = load_spec(args.spec)
    except Exception as exc:  # noqa: BLE001 - report any input problem the same way
        print(f"ERROR cannot read input: {exc}", file=sys.stderr)
        return 2

    gen_ops = operations(generated, strip_base=True)
    spec_ops = operations(spec, strip_base=False)
    errors, warnings = [], []

    for key in sorted(spec_ops.keys() - gen_ops.keys()):
        errors.append(f"MISSING in implementation: {key[0]} {spec_ops[key]['path']}")
    for key in sorted(gen_ops.keys() - spec_ops.keys()):
        errors.append(f"UNDOCUMENTED in spec:      {key[0]} {gen_ops[key]['path']}")

    for key in sorted(spec_ops.keys() & gen_ops.keys()):
        s, g = spec_ops[key], gen_ops[key]
        label = f"{key[0]} {s['path']}"
        # The spec may document alternative success codes (e.g. 200 or 201 for an idempotent add);
        # the implementation's primary code must be one of them and it must not invent new ones.
        if not g["success"] or not g["success"] <= s["success"]:
            errors.append(f"SUCCESS CODE mismatch {label}: spec {sorted(s['success'])} vs app {sorted(g['success'])}")
        missing_params = s["params"] - g["params"]
        extra_params = g["params"] - s["params"]
        if missing_params:
            warnings.append(f"params only in spec {label}: {sorted(p[1] for p in missing_params)}")
        if extra_params:
            warnings.append(f"params only in app  {label}: {sorted(p[1] for p in extra_params)}")

    print(f"spec operations: {len(spec_ops)}, implementation operations: {len(gen_ops)}, "
          f"matched: {len(spec_ops.keys() & gen_ops.keys())}")
    for w in warnings:
        print(f"WARN  {w}")
    for e in errors:
        print(f"FAIL  {e}")
    if errors:
        print(f"RESULT: {len(errors)} mismatch(es)")
        return 1
    print("RESULT: implementation conforms to docs/openapi.yaml (paths, methods, success codes)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
