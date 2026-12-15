import json
import os
import subprocess
import sys
import pytest

REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, os.path.join(REPO_ROOT, "testing", "test-cases"))
from catalogs.load_catalog import get_load_cases

_LOAD_CASES = get_load_cases()


@pytest.mark.load
@pytest.mark.parametrize("case", _LOAD_CASES, ids=[c["id"] for c in _LOAD_CASES])
def test_load_performance_case(case):
    """Validate k6 load profile scripts/thresholds and execute when ENABLE_K6_LIVE=true."""
    base_dir = os.path.dirname(__file__)
    thresholds_path = os.path.join(base_dir, "thresholds", "sla_thresholds.json")
    profiles_path = os.path.join(base_dir, "scenarios", "load_profiles.json")
    assert os.path.exists(thresholds_path)
    assert os.path.exists(profiles_path)

    thresholds = json.load(open(thresholds_path, encoding="utf-8"))
    assert "smoke_1vu" in thresholds

    if os.getenv("ENABLE_K6_LIVE", "false").lower() != "true":
        pytest.skip("k6 live load execution disabled (set ENABLE_K6_LIVE=true with k6 installed and local PHP running)")

    script = os.path.join(base_dir, "scripts", "smoke_1vu.js")
    res = subprocess.run(["k6", "run", script], check=False)
    assert res.returncode == 0
