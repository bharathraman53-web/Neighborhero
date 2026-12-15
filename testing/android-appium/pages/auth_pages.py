from appium.webdriver.common.appiumby import AppiumBy
from pages.base_page import AndroidBasePage


class AndroidAuthPages(AndroidBasePage):
    WELCOME_GET_STARTED = "Get Started"
    WELCOME_LOGIN = "Log In"
    CREATE_ACCOUNT_SUBMIT = "Create Account"
    LOGIN_SUBMIT = "Sign In"
    COMPLETE_PROFILE_BTN = "Complete Profile"
    FORGOT_PASSWORD_LINK = "Forgot Password?"

    def open_login(self):
        if self.is_visible(self.by_text_contains(self.WELCOME_LOGIN)):
            self.tap_text(self.WELCOME_LOGIN)

    def fill_credentials(self, email_or_phone: str, password: str):
        fields = self.driver.find_elements(AppiumBy.CLASS_NAME, "android.widget.EditText")
        if len(fields) >= 2:
            fields[0].clear()
            fields[0].send_keys(email_or_phone)
            fields[1].clear()
            fields[1].send_keys(password)

    def select_skill_chip(self, skill_name: str):
        self.tap_text(skill_name)

    def submit_profile(self):
        self.tap_text(self.COMPLETE_PROFILE_BTN)
