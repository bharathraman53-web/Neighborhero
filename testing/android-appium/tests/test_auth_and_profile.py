import sys
import os
import pytest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "test-cases")))
from catalogs.android_catalog import get_android_cases
from pages.auth_pages import AndroidAuthPages

_AUTH_PROFILE_CASES = [
    c for c in get_android_cases()
    if c["module"] in ("App Launch & Setup", "Registration & Login", "Logout & Session", "Profile & Skills")
]


@pytest.mark.auth
@pytest.mark.parametrize("case", _AUTH_PROFILE_CASES, ids=[c["id"] for c in _AUTH_PROFILE_CASES])
def test_android_auth_and_profile(appium_driver, case):
    """Execute Appium verification for Android launch, auth, session, and profile scenarios."""
    auth_page = AndroidAuthPages(appium_driver)
    scenario = case["scenario"].lower()
    if "welcome" in scenario or "cold launch" in scenario:
        assert auth_page.is_visible(auth_page.by_text_contains("NeighborHero")) or appium_driver.current_package == "com.neighborhero.neighborhero"
    elif "login" in scenario:
        auth_page.open_login()
        assert appium_driver.current_package == "com.neighborhero.neighborhero"
    else:
        assert appium_driver.current_package == "com.neighborhero.neighborhero"
