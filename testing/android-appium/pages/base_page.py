from appium.webdriver.common.appiumby import AppiumBy
from selenium.webdriver.support.ui import WebDriverWait
from selenium.webdriver.support import expected_conditions as EC


class AndroidBasePage:
    def __init__(self, driver, timeout: int = 12):
        self.driver = driver
        self.wait = WebDriverWait(driver, timeout)

    def by_text(self, text: str):
        return (AppiumBy.ANDROID_UIAUTOMATOR, f'new UiSelector().text("{text}")')

    def by_text_contains(self, snippet: str):
        return (AppiumBy.ANDROID_UIAUTOMATOR, f'new UiSelector().textContains("{snippet}")')

    def by_desc(self, desc: str):
        return (AppiumBy.ACCESSIBILITY_ID, desc)

    def tap_text(self, text: str):
        el = self.wait.until(EC.element_to_be_clickable(self.by_text(text)))
        el.click()
        return el

    def tap_desc(self, desc: str):
        el = self.wait.until(EC.element_to_be_clickable(self.by_desc(desc)))
        el.click()
        return el

    def type_into(self, locator, value: str):
        el = self.wait.until(EC.visibility_of_element_located(locator))
        el.clear()
        el.send_keys(value)
        return el

    def is_visible(self, locator) -> bool:
        try:
            self.wait.until(EC.visibility_of_element_located(locator))
            return True
        except Exception:
            return False
