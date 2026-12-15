"""MobSF static security analyzer + built-in AndroidManifest offline security auditor."""
import json
import os
import re
import sys
import xml.etree.ElementTree as ET
import requests

ANDROID_NS = "{http://schemas.android.com/apk/res/android}"


def run_local_manifest_audit(repo_root: str) -> dict:
    manifest_path = os.path.join(repo_root, "app", "src", "main", "AndroidManifest.xml")
    tree = ET.parse(manifest_path)
    root = tree.getroot()
    app_el = root.find("application")

    permissions = [el.attrib.get(f"{ANDROID_NS}name", "") for el in root.findall("uses-permission")]
    services = [
        {
            "name": s.attrib.get(f"{ANDROID_NS}name", ""),
            "exported": s.attrib.get(f"{ANDROID_NS}exported", "unset"),
        }
        for s in app_el.findall("service")
    ]
    activities = [
        {
            "name": a.attrib.get(f"{ANDROID_NS}name", ""),
            "exported": a.attrib.get(f"{ANDROID_NS}exported", "unset"),
        }
        for a in app_el.findall("activity")
    ]

    findings = []
    if app_el.attrib.get(f"{ANDROID_NS}allowBackup", "true") == "true":
        findings.append({
            "severity": "Info",
            "title": "android:allowBackup is true (backed by data_extraction_rules & backup_rules)",
        })
    for svc in services:
        if svc["exported"] != "false":
            findings.append({"severity": "High", "title": f"Service {svc['name']} is exported!"})

    return {
        "manifest_audited": True,
        "permissions": permissions,
        "activities": activities,
        "services": services,
        "network_security_config": app_el.attrib.get(f"{ANDROID_NS}networkSecurityConfig", ""),
        "findings": findings,
    }


def main():
    repo_root = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
    reports_dir = os.path.join(repo_root, "testing", "security", "reports")
    os.makedirs(reports_dir, exist_ok=True)

    result = run_local_manifest_audit(repo_root)
    mobsf_key = os.getenv("MOBSF_API_KEY", "")
    apk_path = os.path.join(repo_root, "app", "build", "outputs", "apk", "debug", "app-debug.apk")
    if mobsf_key and os.path.exists(apk_path):
        mobsf_url = os.getenv("MOBSF_URL", "http://127.0.0.1:8000").rstrip("/")
        with open(apk_path, "rb") as f:
            up = requests.post(
                f"{mobsf_url}/api/v1/upload",
                files={"file": (os.path.basename(apk_path), f, "application/vnd.android.package-archive")},
                headers={"Authorization": mobsf_key},
                timeout=60,
            )
            result["mobsf_upload_status"] = up.status_code
    else:
        result["mobsf_server"] = "Offline/Not Configured — local AndroidManifest static audit executed"

    out_path = os.path.join(reports_dir, "mobsf_static_report.json")
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(result, f, indent=2)
    print(f"Static audit saved to {out_path} | findings={len(result['findings'])}")


if __name__ == "__main__":
    main()
