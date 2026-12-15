from selenium.webdriver.common.by import By
from pages.base_page import WebBasePage


class WebAuthPages(WebBasePage):
    EMAIL_OR_PHONE_INPUT = (By.CSS_SELECTOR, "input[type='text'], input[name='email'], input[name='emailOrPhone']")
    PASSWORD_INPUT = (By.CSS_SELECTOR, "input[type='password']")
    SUBMIT_BTN = (By.CSS_SELECTOR, "button[type='submit']")

    def login(self, identifier: str, password: str):
        self.visit("/login")
        self.fill(*self.EMAIL_OR_PHONE_INPUT, identifier)
        self.fill(*self.PASSWORD_INPUT, password)
        self.click(*self.SUBMIT_BTN)

    def open_register(self):
        self.visit("/register")

    def open_forgot_password(self):
        self.visit("/forgot-password")
