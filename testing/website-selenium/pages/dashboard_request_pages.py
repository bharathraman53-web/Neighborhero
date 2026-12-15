from selenium.webdriver.common.by import By
from pages.base_page import WebBasePage


class WebDashboardRequestPages(WebBasePage):
    def open_home(self):
        self.visit("/home")

    def open_create_request(self):
        self.visit("/requests/new")

    def open_nearby_requests(self):
        self.visit("/requests/nearby")

    def select_category(self, category: str):
        btn = self.driver.find_element(By.XPATH, f"//button[normalize-space()='{category}']")
        btn.click()

    def has_workspace_toggle(self) -> bool:
        text = self.body_text()
        return "WORKSPACE VIEW" in text or ("Requesting" in text and "Helping" in text)
