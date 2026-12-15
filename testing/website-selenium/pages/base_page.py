from selenium.webdriver.common.by import By
from selenium.webdriver.support.ui import WebDriverWait
from selenium.webdriver.support import expected_conditions as EC
from config.settings import WEB_BASE_URL


class WebBasePage:
    def __init__(self, driver, timeout: int = 10):
        self.driver = driver
        self.wait = WebDriverWait(driver, timeout)

    def visit(self, route_path: str):
        self.driver.get(f"{WEB_BASE_URL.rstrip('/')}{route_path}")

    def wait_for_url_contains(self, snippet: str):
        self.wait.until(EC.url_contains(snippet))

    def click(self, by: By, selector: str):
        el = self.wait.until(EC.element_to_be_clickable((by, selector)))
        el.click()
        return el

    def fill(self, by: By, selector: str, value: str):
        el = self.wait.until(EC.visibility_of_element_located((by, selector)))
        el.clear()
        el.send_keys(value)
        return el

    def body_text(self) -> str:
        return self.driver.find_element(By.TAG_NAME, "body").text

    def has_horizontal_overflow(self) -> bool:
        return bool(
            self.driver.execute_script(
                "return document.documentElement.scrollWidth > document.documentElement.clientWidth;"
            )
        )
