import os


def get_android_capabilities() -> dict:
    """Build UiAutomator2 capabilities for the NeighborHero Android app."""
    apk_path = os.getenv("NEIGHBORHERO_APK_PATH", "")
    caps = {
        "platformName": "Android",
        "appium:automationName": "UiAutomator2",
        "appium:deviceName": os.getenv("ANDROID_DEVICE_NAME", "Android Emulator"),
        "appium:platformVersion": os.getenv("ANDROID_PLATFORM_VERSION", "14"),
        "appium:appPackage": "com.neighborhero.neighborhero",
        "appium:appActivity": ".MainActivity",
        "appium:noReset": os.getenv("APPIUM_NO_RESET", "true").lower() == "true",
        "appium:newCommandTimeout": 180,
        "appium:autoGrantPermissions": False,
    }
    if apk_path:
        caps["appium:app"] = apk_path
    return caps


APPIUM_SERVER_URL = os.getenv("APPIUM_SERVER_URL", "http://127.0.0.1:4723")
APP_PACKAGE = "com.neighborhero.neighborhero"
MAIN_ACTIVITY = ".MainActivity"
SOS_DEEP_LINK_ACTION = "com.neighborhero.neighborhero.OPEN_SOS_DETAIL"
