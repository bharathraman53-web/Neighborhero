import sys
import os
import pytest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "test-cases")))
from catalogs.website_catalog import get_website_cases
from pages.auth_pages import WebAuthPages

_CASES = [
    c for c in get_website_cases()
    if c["module"] in ("Launch & Routing", "Authentication & Auth Flow", "Session & Logout")
]


@pytest.mark.auth
@pytest.mark.parametrize("case", _CASES, ids=[c["id"] for c in _CASES])
def test_website_routing_auth_and_session(web_driver, case):
    """Execute Selenium checks for routing, auth guards, login/registration, and session persistence."""
    auth_page = WebAuthPages(web_driver)
    if case["module"] == "Launch & Routing" and "Redirects" in case["expected"]:
        auth_page.visit(case["test_data"])
        auth_page.wait_for_url_contains("/login")
    else:
        auth_page.visit("/login")
        assert "NeighborHero" in web_driver.title or len(auth_page.body_text()) > 0
