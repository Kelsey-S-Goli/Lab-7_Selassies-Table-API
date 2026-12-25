"""Reads the raw results Allure's JUnit adapter writes, one *-result.json file per test."""
import json
from pathlib import Path


def load(directory):
    results = [json.loads(p.read_text(encoding="utf-8")) for p in Path(directory).glob("*-result.json")]
    return [
        {
            "test": r.get("fullName", r["name"]).removeprefix("com.selassies.apitests."),
            "name": r["name"],
            "suite": next((l["value"] for l in r.get("labels", []) if l["name"] == "feature"), ""),
            "status": r["status"],
            "message": (r.get("statusDetails") or {}).get("message", ""),
        }
        for r in results
    ]
