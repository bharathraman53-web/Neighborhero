# NeighborHero Testing Architecture & Safety Guidelines

## 1. Shared System Under Test
- **Android Application:** `com.neighborhero.neighborhero` (`.MainActivity`, `OPEN_SOS_DETAIL` deep link)
- **React Website:** `http://localhost:5173/` (Vite proxy to PHP REST API)
- **PHP REST API:** `backend/neighborhero-api/routes/api.php`
- **Database:** MySQL `neighborhero_db`

## 2. Safety & Security Rules
- **Local-only targets:** Security scans (`run_zap_scan.py`) and k6 scripts (`common.js`) enforce `localhost` / `127.0.0.1` allowlists.
- **No secret commits:** `.env`, service-account JSON keys, Bearer tokens, and generated reports are excluded via `testing/.gitignore` and root `.gitignore`.
- **No destructive mutations:** Tests use dedicated test accounts (`NEIGHBORHERO_TEST_EMAIL`) and never truncate or alter real user data.
- **Manual gating for heavy jobs:** 25/50/100 VU stress, spike, endurance, and active ZAP scans are restricted to `workflow_dispatch` manual runs in GitHub Actions.

## 3. Excel Workbook (`NeighborHero_Complete_Testing_Suite.xlsx`)
- Contains 5 sheets: `Android Appium`, `Website Selenium`, `Security Testing`, `Load Testing`, and `Summary Dashboard`.
- All 1,200 cases initialize to `Not Executed`.
- `Summary Dashboard` computes `Total Test Cases`, `Total Executed`, `Passed`, `Failed`, `Blocked`, `Not Executed`, and `Pass Percentage` dynamically via Excel `COUNTA`, `COUNTIF`, `SUM`, and `IF` formulas.
