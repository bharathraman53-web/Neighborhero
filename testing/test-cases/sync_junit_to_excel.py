"""Sync pytest JUnit XML results into NeighborHero_Complete_Testing_Suite.xlsx honestly.

- Passed JUnit testcase -> Execution Status = 'Passed'
- Failed/Error JUnit testcase -> Execution Status = 'Failed'
- Skipped JUnit testcase -> Execution Status = 'Blocked' (with skip reason in Remarks)
Never marks skipped or unexecuted tests as Passed.
"""
import os
import re
import xml.etree.ElementTree as ET
import openpyxl

REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
XLSX_PATH = os.path.join(REPO_ROOT, "testing", "test-cases", "NeighborHero_Complete_Testing_Suite.xlsx")

SUITE_XML_MAP = {
    "Android Appium": os.path.join(REPO_ROOT, "testing", "reports", "android-junit.xml"),
    "Website Selenium": os.path.join(REPO_ROOT, "testing", "reports", "website-junit.xml"),
    "Security Testing": os.path.join(REPO_ROOT, "testing", "security", "reports", "security-junit.xml"),
    "Load Testing": os.path.join(REPO_ROOT, "testing", "load-testing", "reports", "load-junit.xml"),
}

ID_PATTERN = re.compile(r"\[((?:AND|WEB|SEC|LOAD)-\d{3})\]")


def parse_junit_results(xml_path: str) -> dict:
    results = {}
    if not os.path.exists(xml_path):
        return results
    tree = ET.parse(xml_path)
    for tc in tree.getroot().iter("testcase"):
        name = tc.attrib.get("name", "")
        m = ID_PATTERN.search(name)
        if not m:
            continue
        cid = m.group(1)
        failure = tc.find("failure")
        error = tc.find("error")
        skipped = tc.find("skipped")
        if failure is not None:
            results[cid] = ("Failed", failure.attrib.get("message", "Test failed")[:250], "Failed in pytest run")
        elif error is not None:
            results[cid] = ("Failed", error.attrib.get("message", "Test error")[:250], "Error in pytest run")
        elif skipped is not None:
            msg = skipped.attrib.get("message", "Skipped due to missing runtime/dependency")[:250]
            results[cid] = ("Blocked", f"Skipped: {msg}", msg)
        else:
            time_s = tc.attrib.get("time", "0")
            results[cid] = ("Passed", f"Automated check passed in {time_s}s", "Executed via pytest")
    return results


def main():
    wb = openpyxl.load_workbook(XLSX_PATH)
    summary = {}
    for sheet_name, xml_path in SUITE_XML_MAP.items():
        ws = wb[sheet_name]
        parsed = parse_junit_results(xml_path)
        counts = {"Passed": 0, "Failed": 0, "Blocked": 0, "Not Executed": 0}
        for row in range(2, ws.max_row + 1):
            cid = ws.cell(row, 1).value
            if cid in parsed:
                status, actual, remark = parsed[cid]
                ws.cell(row, 10, actual)
                ws.cell(row, 11, status)
                ws.cell(row, 16, remark)
                counts[status] += 1
            else:
                counts[ws.cell(row, 11).value or "Not Executed"] += 1
        summary[sheet_name] = counts

    wb.save(XLSX_PATH)
    print("Synced JUnit XML results into Excel:")
    for s, c in summary.items():
        print(f"  {s}: {c}")


if __name__ == "__main__":
    main()
