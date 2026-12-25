"""Passes only if the suite reacted to an injected fault as expected. Used by fault-injection/run.sh."""
import sys
from pathlib import Path

from allure_results import load

fault, must_fail_file, results_dir = sys.argv[1:]
results = load(results_dir)
must_fail = set(Path(must_fail_file).read_text(encoding="utf-8").split())
failed = {r["test"] for r in results if r["status"] in ("failed", "broken")}

if not results:
    sys.exit(f"FAIL {fault}: the suite produced no results")
if not must_fail:
    if failed:
        sys.exit(f"FAIL {fault}: this change is harmless, but these tests failed: {sorted(failed)}")
    print(f"OK {fault}: all {len(results)} tests tolerated the change")
elif missed := must_fail - failed:
    sys.exit(f"FAIL {fault}: the suite did NOT catch it. Still passing: {sorted(missed)}")
else:
    print(f"OK {fault}: caught by {len(failed)} tests, including {sorted(must_fail)}")
