# NeighborHero Automated Testing Framework

Complete multi-layer QA, security, and load testing suite for NeighborHero (Android app, React website, PHP REST API, and MySQL database).

## Structure

```text
testing/
├── android-appium/        # 300 Appium + pytest test cases (AND-001..AND-300)
├── website-selenium/      # 300 Selenium + pytest test cases (WEB-001..WEB-300)
├── security/              # 300 Security checks (SEC-001..SEC-300), OWASP ZAP, MobSF
├── load-testing/          # 300 k6 load & performance cases (LOAD-001..LOAD-300)
├── test-data/             # Official 10 categories, endpoint inventory, env var templates
├── reports/               # Generated HTML/XML reports & failure screenshots (gitignored)
├── documentation/         # Architecture & test execution guide
└── test-cases/
    └── NeighborHero_Complete_Testing_Suite.xlsx   # 1,200 test cases + Summary Dashboard
```

## Prerequisites

1. Python 3.11+ (`python -m venv testing/.venv`)
2. Install dependencies:
   - Android Appium: `pip install -r testing/android-appium/requirements.txt`
   - Website Selenium: `pip install -r testing/website-selenium/requirements.txt`
3. Optional runtime tools for live execution:
   - Appium 2 (`npm install -g appium`) + UiAutomator2 + Android emulator/device
   - Chrome/Edge/Firefox WebDriver for Selenium against `http://localhost:5173/`
   - k6 (`https://k6.io/`) for live API load testing
   - OWASP ZAP Docker (`ghcr.io/zaproxy/zaproxy:stable`) and MobSF for full dynamic/APK scans

## Quick Execution Commands

### 1. Android Appium (`300` cases)
```powershell
cd testing\android-appium
..\.venv\Scripts\pytest.exe --collect-only -q
# Live run against connected emulator/device:
$env:ENABLE_APPIUM_LIVE="true"; ..\.venv\Scripts\pytest.exe --html=..\reports\android-appium-report.html --self-contained-html
```

### 2. Website Selenium (`300` cases)
```powershell
cd testing\website-selenium
..\.venv\Scripts\pytest.exe --collect-only -q
# Live run against http://localhost:5173/:
$env:ENABLE_SELENIUM_LIVE="true"; ..\.venv\Scripts\pytest.exe --html=..\reports\website-selenium-report.html --self-contained-html
```

### 3. Security Testing (`300` cases)
```powershell
cd testing\security\api-security
..\..\.venv\Scripts\python.exe ..\mobsf\run_mobsf_scan.py
..\..\.venv\Scripts\pytest.exe --html=..\reports\security-report.html --self-contained-html
```

### 4. Load & Performance (`300` cases + k6 scripts)
```powershell
cd testing\load-testing
..\.venv\Scripts\pytest.exe --collect-only -q
k6 run scripts/smoke_1vu.js
```

## Regenerating the 1,200-Case Excel Workbook
```powershell
testing\.venv\Scripts\python.exe testing\test-cases\generate_workbook.py
```
