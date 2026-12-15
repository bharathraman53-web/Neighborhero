import os

WEB_BASE_URL = os.getenv("NEIGHBORHERO_WEB_URL", "http://localhost:5173")
API_BASE_URL = os.getenv("NEIGHBORHERO_API_URL", "http://localhost/neighborhero-api/public")
BROWSER = os.getenv("SELENIUM_BROWSER", "chrome").lower()
HEADLESS = os.getenv("SELENIUM_HEADLESS", "true").lower() == "true"
TEST_EMAIL = os.getenv("NEIGHBORHERO_TEST_EMAIL", "")
TEST_PASSWORD = os.getenv("NEIGHBORHERO_TEST_PASSWORD", "")
