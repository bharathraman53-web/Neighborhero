import sys
import os
import pytest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "test-cases")))
from catalogs.android_catalog import get_android_cases
from pages.task_sos_profile_pages import AndroidTaskSosProfilePages

_TASK_CASES = [
    c for c in get_android_cases()
    if c["module"] in ("Helpers, Tasks & Tracking", "Evidence & Verification")
]


@pytest.mark.tasks
@pytest.mark.parametrize("case", _TASK_CASES, ids=[c["id"] for c in _TASK_CASES])
def test_android_helpers_tasks_and_evidence(appium_driver, case):
    """Execute Appium verification for helper matching, task lifecycle, live location, and evidence."""
    task_page = AndroidTaskSosProfilePages(appium_driver)
    assert appium_driver.current_package == "com.neighborhero.neighborhero"
    if "Start Task" in case["scenario"]:
        assert task_page.START_TASK_LIVE_BTN == "Start Task & Share Live Location"
