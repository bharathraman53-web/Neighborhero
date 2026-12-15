from pages.base_page import AndroidBasePage


class AndroidTaskSosProfilePages(AndroidBasePage):
    START_TASK_LIVE_BTN = "Start Task & Share Live Location"
    SUBMIT_COMPLETION_BTN = "Submit Completion"
    VERIFY_COMPLETION_BTN = "Verify & Approve"
    SOS_TRIGGER_BTN = "Trigger SOS"
    SOS_ON_THE_WAY_BTN = "On the Way"
    SOS_ARRIVED_BTN = "Arrived"
    SOS_COMPLETE_BTN = "Complete SOS"
    EDIT_PROFILE_MENU = "Edit Profile & Skills"
    SAVE_CHANGES_BTN = "Save Changes"
    LOGOUT_MENU = "Log Out"

    def open_edit_profile(self):
        self.tap_text(self.EDIT_PROFILE_MENU)

    def start_task_and_share_location(self):
        self.tap_text(self.START_TASK_LIVE_BTN)

    def tap_logout_and_confirm(self):
        self.tap_text(self.LOGOUT_MENU)
        self.tap_text("Log Out")
