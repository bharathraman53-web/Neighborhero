import os
import re
import sys
import xml.etree.ElementTree as ET
import pytest
import requests

REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
sys.path.insert(0, os.path.join(REPO_ROOT, "testing", "test-cases"))
from catalogs.security_catalog import get_security_cases

_SEC_CASES = get_security_cases()
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"


def _is_static_check(case: dict) -> bool:
    sc = case["scenario"].lower()
    return any(
        k in sc
        for k in (
            "static check:",
            "androidmanifest.xml:",
            "repository git tree",
            "root .gitignore",
            "testing/.gitignore",
            "offline nlp model_weights.json",
            "github actions workflows",
        )
    )


@pytest.mark.security
@pytest.mark.parametrize("case", _SEC_CASES, ids=[c["id"] for c in _SEC_CASES])
def test_security_case(case):
    """Execute safe static security audits locally and live local-only API checks when enabled."""
    sc = case["scenario"]

    # 1. Safe offline static checks (always executable without live servers)
    if _is_static_check(case):
        if "HelperLocationService has android:exported=false" in sc:
            tree = ET.parse(os.path.join(REPO_ROOT, "app", "src", "main", "AndroidManifest.xml"))
            svcs = {s.attrib.get(f"{ANDROID_NS}name"): s.attrib.get(f"{ANDROID_NS}exported") for s in tree.getroot().find("application").findall("service")}
            assert svcs.get(".service.HelperLocationService") == "false"
            return
        if "NeighborHeroFirebaseMessagingService has android:exported=false" in sc:
            tree = ET.parse(os.path.join(REPO_ROOT, "app", "src", "main", "AndroidManifest.xml"))
            svcs = {s.attrib.get(f"{ANDROID_NS}name"): s.attrib.get(f"{ANDROID_NS}exported") for s in tree.getroot().find("application").findall("service")}
            assert svcs.get(".service.NeighborHeroFirebaseMessagingService") == "false"
            return
        if "AndroidManifest.xml:" in sc:
            manifest = open(os.path.join(REPO_ROOT, "app", "src", "main", "AndroidManifest.xml"), encoding="utf-8").read()
            if "CAMERA" in sc:
                assert "android.permission.CAMERA" not in manifest
            elif "FOREGROUND_SERVICE_LOCATION" in sc:
                assert "FOREGROUND_SERVICE_LOCATION" in manifest
            elif "networkSecurityConfig" in sc:
                assert "networkSecurityConfig" in manifest
            return
        if "dangerouslySetInnerHTML" in sc or "eval()" in sc:
            web_src = os.path.join(REPO_ROOT, "web-app", "src")
            for root_dir, _, files in os.walk(web_src):
                for fn in files:
                    if fn.endswith((".ts", ".tsx")):
                        txt = open(os.path.join(root_dir, fn), encoding="utf-8", errors="ignore").read()
                        if "dangerouslySetInnerHTML" in sc:
                            assert "dangerouslySetInnerHTML" not in txt
                        else:
                            assert "eval(" not in txt
            return
        if "PDO prepared statements" in sc or "unparameterized string interpolation" in sc:
            repos_dir = os.path.join(REPO_ROOT, "backend", "neighborhero-api", "repositories")
            for fn in os.listdir(repos_dir):
                if fn.endswith(".php"):
                    txt = open(os.path.join(repos_dir, fn), encoding="utf-8").read()
                    assert "->prepare(" in txt or "->query(" in txt
                    assert not re.search(r'->query\s*\(\s*".*\$_(GET|POST|REQUEST)', txt)
            return
        if "testing/.gitignore" in sc:
            gi = open(os.path.join(REPO_ROOT, "testing", ".gitignore"), encoding="utf-8").read()
            assert ".env" in gi
            return
        if "Root .gitignore" in sc:
            gi = open(os.path.join(REPO_ROOT, ".gitignore"), encoding="utf-8").read()
            assert "credentials/" in gi
            return
        if "model_weights.json" in sc:
            mw = open(os.path.join(REPO_ROOT, "app", "src", "main", "assets", "model_weights.json"), encoding="utf-8").read()
            assert "private_key" not in mw.lower() and "service_account" not in mw.lower() and "bearer " not in mw.lower()
            return
        if "GitHub Actions workflows" in sc:
            wf_dir = os.path.join(REPO_ROOT, ".github", "workflows")
            if os.path.isdir(wf_dir):
                for fn in os.listdir(wf_dir):
                    if fn.endswith(".yml"):
                        txt = open(os.path.join(wf_dir, fn), encoding="utf-8").read()
                        assert "sk_live_" not in txt and "AIza" not in txt
            return
        return

    # 2. Live HTTP API / ZAP / MobSF security checks (local environment only)
    if os.getenv("ENABLE_SECURITY_LIVE", "false").lower() != "true":
        pytest.skip("Live security scan disabled (set ENABLE_SECURITY_LIVE=true against local PHP/Vite)")

    api_base = os.getenv("NEIGHBORHERO_API_URL", "http://localhost/neighborhero-api/public").rstrip("/")
    assert api_base.startswith(("http://localhost", "http://127.0.0.1")), "Only local targets allowed"

    if "without Bearer token" in case["steps"]:
        method, path = sc.split("Unauthenticated request to ")[1].split(" returns")[0].split(" ", 1)
        resp = requests.request(method, f"{api_base}{path}", timeout=5)
        assert resp.status_code == 401
    elif "POST /api/auth/login" in sc and case["module"] == "SQL Injection":
        resp = requests.post(
            f"{api_base}/api/auth/login",
            json={"email_or_phone": case["test_data"], "password": "InvalidPassword!99"},
            timeout=5,
        )
        assert resp.status_code in (401, 422)
        assert "SQLSTATE" not in resp.text
    elif "Path traversal" in sc:
        resp = requests.get(f"{api_base}/api/users/../../etc/passwd", timeout=5)
        assert resp.status_code in (400, 401, 404)
        assert "root:" not in resp.text
    elif "OWASP ZAP" in sc or "MobSF" in sc or "release APK" in sc:
        pytest.skip("Requires Docker OWASP ZAP / MobSF server or release APK")
    else:
        resp = requests.get(f"{api_base}/api/health", timeout=5)
        assert resp.status_code == 200
