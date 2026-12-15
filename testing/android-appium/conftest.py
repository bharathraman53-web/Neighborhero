import os
import datetime
import pytest
from appium import webdriver
from appium.options.android import UiAutomator2Options
from config.capabilities import APPIUM_SERVER_URL, get_android_capabilities


@pytest.fixture(scope="session")
def appium_driver():
    """Connect to a live Appium server and Android device/emulator when available."""
    if os.getenv("ENABLE_APPIUM_LIVE", "false").lower() != "true":
        pytest.skip("Appium live execution disabled (set ENABLE_APPIUM_LIVE=true with running Appium + emulator/device)")

    options = UiAutomator2Options().load_capabilities(get_android_capabilities())
    driver = webdriver.Remote(APPIUM_SERVER_URL, options=options)
    driver.implicitly_wait(5)
    yield driver
    driver.quit()


@pytest.hookimpl(hookwrapper=True)
def pytest_runtest_makereport(item, call):
    outcome = yield
    report = outcome.get_result()
    if report.when == "call" and report.failed:
        driver = item.funcargs.get("appium_driver")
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
