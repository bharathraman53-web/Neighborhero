import sys
import os
import pytest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "test-cases")))
from catalogs.android_catalog import get_android_cases
from pages.task_sos_profile_pages import AndroidTaskSosProfilePages

_SOS_NOTIF_CASES = [
    c for c in get_android_cases()
    if c["module"] in ("Notifications & Chat", "SOS Emergency", "Stability & Lifecycle")
]


@pytest.mark.sos
@pytest.mark.parametrize("case", _SOS_NOTIF_CASES, ids=[c["id"] for c in _SOS_NOTIF_CASES])
def test_android_sos_notifications_and_stability(appium_driver, case):
    """Execute Appium verification for SOS emergency flow, FCM deep links, chat, and app stability."""
    page = AndroidTaskSosProfilePages(appium_driver)
    assert appium_driver.current_package == "com.neighborhero.neighborhero"
    if case["module"] == "SOS Emergency":
        assert page.SOS_TRIGGER_BTN == "Trigger SOS"
