import os
import datetime
import pytest
from selenium import webdriver
from selenium.webdriver.chrome.options import Options as ChromeOptions
from selenium.webdriver.firefox.options import Options as FirefoxOptions
from selenium.webdriver.edge.options import Options as EdgeOptions
from config.settings import BROWSER, HEADLESS


@pytest.fixture(scope="session")
def web_driver():
    """Launch a Selenium browser session when live website testing is enabled."""
    if os.getenv("ENABLE_SELENIUM_LIVE", "false").lower() != "true":
        pytest.skip("Selenium live execution disabled (set ENABLE_SELENIUM_LIVE=true with http://localhost:5173/ running)")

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

    driver.implicitly_wait(4)
    yield driver
    driver.quit()


@pytest.hookimpl(hookwrapper=True)
def pytest_runtest_makereport(item, call):
    outcome = yield
    report = outcome.get_result()
    if report.when == "call" and report.failed:
        driver = item.funcargs.get("web_driver")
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
