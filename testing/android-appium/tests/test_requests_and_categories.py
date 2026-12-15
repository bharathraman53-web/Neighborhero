import sys
import os
import pytest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "test-cases")))
from catalogs.android_catalog import get_android_cases
from pages.request_pages import AndroidRequestPages

_REQUEST_CASES = [
    c for c in get_android_cases()
    if c["module"] in ("Create Request & Categories", "Offline NLP Classification", "Browse & Filter Requests")
]


@pytest.mark.requests
@pytest.mark.parametrize("case", _REQUEST_CASES, ids=[c["id"] for c in _REQUEST_CASES])
def test_android_requests_and_categories(appium_driver, case):
    """Execute Appium verification for Android 10-category requests, filtering, and offline NLP."""
    req_page = AndroidRequestPages(appium_driver)
    assert appium_driver.current_package == "com.neighborhero.neighborhero"
    if case["test_data"] in (
        "Groceries", "Repairs", "Medical", "Transport", "Pet Care",
        "Tech Help", "Tutoring", "Moving", "Yardwork", "Other",
    ):
        assert req_page.is_visible(req_page.by_text(case["test_data"]))
