from pages.base_page import WebBasePage


class WebTaskProfileSosPages(WebBasePage):
    def open_profile(self):
        self.visit("/profile")

    def open_edit_profile(self):
        self.visit("/profile/edit")

    def open_sos_hub(self):
        self.visit("/sos")

    def open_notifications(self):
        self.visit("/notifications")

    def open_messages(self):
        self.visit("/messages")

    def open_leaderboard(self):
        self.visit("/leaderboard")
