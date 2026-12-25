"""Prints a Markdown summary of a run for the GitHub Actions run page.

Usage: summary.py <allure-results> <outcome>, where outcome is the suite step's own result ("success" or not), so the
headline can never be greener than the build.
"""
import sys
from collections import Counter

from allure_results import load


def first_line(text):
    return text.strip().splitlines()[0].replace("|", "\\|") if text.strip() else ""


results = load(sys.argv[1])
count = Counter("failed" if r["status"] == "broken" else r["status"] for r in results)
passed = sys.argv[2] == "success" and results and not count["failed"]

print("## " + ("✅ No regressions found" if passed else "❌ Do not release"))
if not results:
    print("\nThe suite produced no results; see the job log.")
print(f"\n**{count['passed']} passed, {count['failed']} failed, {count['skipped']} known gaps**\n")
for heading, statuses in (("Failures", ("failed", "broken")), ("Known gaps in the API", ("skipped",))):
    rows = [r for r in results if r["status"] in statuses]
    if rows:
        print(f"### {heading}\n\n| Area | Test | Detail |\n| --- | --- | --- |")
        for r in sorted(rows, key=lambda r: (r["suite"], r["name"])):
            print(f"| {r['suite']} | {r['name']} | {first_line(r['message'])} |")
        print()
print("Full detail: download the **allure-report** artifact below and open `index.html`.")
