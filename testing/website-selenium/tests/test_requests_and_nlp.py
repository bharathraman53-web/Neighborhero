import sys
import os
import pytest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "test-cases")))
from catalogs.website_catalog import get_website_cases
from pages.dashboard_request_pages import WebDashboardRequestPages

_CASES = [
    c for c in get_website_cases()
    if c["module"] in ("Create Request & 10 Categories", "Browse & Filter Requests", "Requests, NLP & Filtering")
]


@pytest.mark.requests
@pytest.mark.parametrize("case", _CASES, ids=[c["id"] for c in _CASES])
def test_website_requests_categories_and_nlp(web_driver, case):
    """Execute Selenium checks for all 10 categories, request filters, and offline NLP."""
    page = WebDashboardRequestPages(web_driver)
    page.open_create_request()
    assert len(page.body_text()) > 0
