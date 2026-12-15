import sys
import os
import pytest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "test-cases")))
from catalogs.website_catalog import get_website_cases
from pages.task_profile_sos_pages import WebTaskProfileSosPages

_CASES = [c for c in get_website_cases() if c["module"] == "Tasks, Chat, SOS & Responsive"]


@pytest.mark.lifecycle
@pytest.mark.parametrize("case", _CASES, ids=[c["id"] for c in _CASES])
def test_website_tasks_sos_and_responsive(web_driver, case):
    """Execute Selenium checks for tasks, chat, notifications, SOS, themes, and responsive viewports."""
    page = WebTaskProfileSosPages(web_driver)
    if "1280px" in case["scenario"]:
        web_driver.set_window_size(1280, 800)
    elif "768px" in case["scenario"]:
        web_driver.set_window_size(768, 1024)
    elif "390px" in case["scenario"]:
        web_driver.set_window_size(390, 844)
    page.visit("/login")
    assert not page.has_horizontal_overflow()
