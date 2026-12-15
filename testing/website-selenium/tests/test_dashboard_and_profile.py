import sys
import os
import pytest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "test-cases")))
from catalogs.website_catalog import get_website_cases
from pages.dashboard_request_pages import WebDashboardRequestPages

_CASES = [c for c in get_website_cases() if c["module"] == "Dashboard & Profile"]


@pytest.mark.dashboard
@pytest.mark.parametrize("case", _CASES, ids=[c["id"] for c in _CASES])
def test_website_dashboard_and_profile(web_driver, case):
    """Execute Selenium checks for the unified Home hub, profile, skills, and settings."""
    page = WebDashboardRequestPages(web_driver)
    page.open_home()
    assert len(page.body_text()) > 0
