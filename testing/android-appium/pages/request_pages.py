from appium.webdriver.common.appiumby import AppiumBy
from pages.base_page import AndroidBasePage


class AndroidRequestPages(AndroidBasePage):
    CREATE_HELP_REQUEST_HEADER = "Create Help Request"
    PUBLISH_TO_COMMUNITY_BTN = "Publish to Community"
    FIND_RECOMMENDED_BTN = "Find a Recommended Helper"
    NEARBY_REQUESTS_TITLE = "Nearby Requests"

    def select_category(self, category: str):
        self.tap_text(category)

    def fill_request_form(self, title: str, description: str, location: str = "Maplewood District"):
        fields = self.driver.find_elements(AppiumBy.CLASS_NAME, "android.widget.EditText")
        if len(fields) >= 2:
            fields[0].clear()
            fields[0].send_keys(title)
            fields[1].clear()
            fields[1].send_keys(description)
        if len(fields) >= 4 and location:
            fields[3].clear()
            fields[3].send_keys(location)

    def publish_to_community(self):
        self.tap_text(self.PUBLISH_TO_COMMUNITY_BTN)

    def find_recommended_helper(self):
        self.tap_text(self.FIND_RECOMMENDED_BTN)
