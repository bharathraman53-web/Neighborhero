import os
import time
import random
import datetime
import pytest
import requests
from selenium import webdriver
from selenium.webdriver.chrome.options import Options as ChromeOptions
from selenium.webdriver.firefox.options import Options as FirefoxOptions
from selenium.webdriver.edge.options import Options as EdgeOptions
from config.settings import BROWSER, HEADLESS, WEB_BASE_URL, API_BASE_URL


def _build_driver():
    if BROWSER == "firefox":
        opts = FirefoxOptions()
        if HEADLESS:
            opts.add_argument("-headless")
        driver = webdriver.Firefox(options=opts)
    elif BROWSER == "edge":
        opts = EdgeOptions()
        if HEADLESS:
            opts.add_argument("--headless=new")
        driver = webdriver.Edge(options=opts)
    else:
        opts = ChromeOptions()
        if HEADLESS:
            opts.add_argument("--headless=new")
        opts.add_argument("--no-sandbox")
        opts.add_argument("--disable-dev-shm-usage")
        opts.add_argument("--window-size=1280,800")
        driver = webdriver.Chrome(options=opts)
    driver.implicitly_wait(3)
    return driver


@pytest.fixture(scope="session")
def web_driver():
    """Unauthenticated Selenium browser session when live website testing is enabled."""
    if os.getenv("ENABLE_SELENIUM_LIVE", "false").lower() != "true":
        pytest.skip("Selenium live execution disabled (set ENABLE_SELENIUM_LIVE=true with http://localhost:5173/ running)")
    driver = _build_driver()
    yield driver
    driver.quit()


@pytest.fixture(scope="session")
def auth_web_driver():
    """Authenticated Selenium session using a dedicated temporary QA account."""
    if os.getenv("ENABLE_SELENIUM_LIVE", "false").lower() != "true":
        pytest.skip("Selenium live execution disabled (set ENABLE_SELENIUM_LIVE=true with http://localhost:5173/ running)")

    ts = int(time.time())
    phone = "9" + "".join(str(random.randint(0, 9)) for _ in range(9))
    email = f"qa_sel_{ts}@neighborhero.local"
    password = f"QaPass!{ts}"
    resp = requests.post(
        f"{API_BASE_URL.rstrip('/')}/api/auth/register",
        json={
            "full_name": "QA Selenium Runner",
            "email": email,
            "phone": phone,
            "password": password,
            "neighborhood": "Maplewood District",
        },
        timeout=8,
    )
    if resp.status_code not in (200, 201):
        pytest.skip(f"Could not register temporary QA user for Selenium: HTTP {resp.status_code}")

    token = resp.json()["data"]["token"]
    driver = _build_driver()
    driver.get(f"{WEB_BASE_URL.rstrip('/')}/login")
    driver.execute_script("window.localStorage.setItem('neighborhero_auth_token', arguments[0]);", token)
    driver.get(f"{WEB_BASE_URL.rstrip('/')}/home")
    yield driver
    try:
        requests.post(
            f"{API_BASE_URL.rstrip('/')}/api/auth/logout",
            headers={"Authorization": f"Bearer {token}"},
            timeout=5,
        )
    except Exception:
        pass
    driver.quit()


@pytest.hookimpl(hookwrapper=True)
def pytest_runtest_makereport(item, call):
    outcome = yield
    report = outcome.get_result()
    if report.when == "call" and report.failed:
        driver = item.funcargs.get("auth_web_driver") or item.funcargs.get("web_driver")
        if driver is not None:
            screenshots_dir = os.path.join(
                os.path.dirname(os.path.dirname(__file__)), "reports", "screenshots"
            )
            os.makedirs(screenshots_dir, exist_ok=True)
            ts = datetime.datetime.now().strftime("%Y%m%d_%H%M%S")
            path = os.path.join(screenshots_dir, f"{item.name}_{ts}.png")
            try:
                driver.save_screenshot(path)
            except Exception:
                pass
