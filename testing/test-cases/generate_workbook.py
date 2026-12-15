"""Generate NeighborHero_Complete_Testing_Suite.xlsx with 1,200 unique test cases and live Summary Dashboard."""
import os
import sys
import openpyxl
from openpyxl.styles import Font, PatternFill, Alignment, Border, Side
from openpyxl.utils import get_column_letter
from openpyxl.worksheet.datavalidation import DataValidation
from openpyxl.formatting.rule import CellIsRule

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from catalogs.android_catalog import get_android_cases
from catalogs.website_catalog import get_website_cases
from catalogs.security_catalog import get_security_cases
from catalogs.load_catalog import get_load_cases

COLUMNS = [
    "Test Case ID",
    "Application / Platform",
    "Module",
    "Testing Category",
    "Test Scenario",
    "Preconditions",
    "Test Steps",
    "Test Data",
    "Expected Result",
    "Actual Result",
    "Execution Status",
    "Priority",
    "Severity",
    "Automation Status",
    "Evidence / Report Reference",
    "Remarks",
]

HEADER_FILL = PatternFill("solid", fgColor="0B4F6C")
HEADER_FONT = Font(name="Calibri", size=11, bold=True, color="FFFFFF")
THIN_BORDER = Border(
    left=Side(style="thin", color="CBD5E1"),
    right=Side(style="thin", color="CBD5E1"),
    top=Side(style="thin", color="CBD5E1"),
    bottom=Side(style="thin", color="CBD5E1"),
)


def populate_sheet(ws, cases, default_report_ref: str):
    ws.freeze_panes = "A2"
    ws.auto_filter.ref = f"A1:P{len(cases) + 1}"

    for col_idx, col_name in enumerate(COLUMNS, 1):
        cell = ws.cell(row=1, column=col_idx, value=col_name)
        cell.fill = HEADER_FILL
        cell.font = HEADER_FONT
        cell.alignment = Alignment(horizontal="center", vertical="center", wrap_text=True)
        cell.border = THIN_BORDER
    ws.row_dimensions[1].height = 28

    for row_idx, c in enumerate(cases, 2):
        values = [
            c["id"],
            c["platform"],
            c["module"],
            c["testing_category"],
            c["scenario"],
            c["preconditions"],
            c["steps"],
            c["test_data"],
            c["expected"],
            "",
            "Not Executed",
            c["priority"],
            c["severity"],
            c["automation_status"],
            default_report_ref,
            "",
        ]
        for col_idx, val in enumerate(values, 1):
            cell = ws.cell(row=row_idx, column=col_idx, value=val)
            cell.font = Font(name="Calibri", size=10)
            cell.alignment = Alignment(vertical="top", wrap_text=True)
            cell.border = THIN_BORDER
        ws.row_dimensions[row_idx].height = 36

    widths = [14, 26, 22, 22, 42, 24, 38, 22, 36, 22, 16, 15, 12, 16, 28, 22]
    for col_idx, w in enumerate(widths, 1):
        ws.column_dimensions[get_column_letter(col_idx)].width = w

    max_row = len(cases) + 1
    status_dv = DataValidation(type="list", formula1='"Not Executed,Passed,Failed,Blocked"', allow_blank=False)
    prio_dv = DataValidation(type="list", formula1='"P0 - Critical,P1 - High,P2 - Medium,P3 - Low"', allow_blank=False)
    sev_dv = DataValidation(type="list", formula1='"Critical,High,Medium,Low"', allow_blank=False)

    ws.add_data_validation(status_dv)
    ws.add_data_validation(prio_dv)
    ws.add_data_validation(sev_dv)

    status_dv.add(f"K2:K{max_row}")
    prio_dv.add(f"L2:L{max_row}")
    sev_dv.add(f"M2:M{max_row}")

    ws.conditional_formatting.add(
        f"K2:K{max_row}",
        CellIsRule(operator="equal", formula=['"Passed"'], fill=PatternFill("solid", fgColor="DCFCE7"), font=Font(color="166534", bold=True)),
    )
    ws.conditional_formatting.add(
        f"K2:K{max_row}",
        CellIsRule(operator="equal", formula=['"Failed"'], fill=PatternFill("solid", fgColor="FEE2E2"), font=Font(color="991B1B", bold=True)),
    )
    ws.conditional_formatting.add(
        f"K2:K{max_row}",
        CellIsRule(operator="equal", formula=['"Blocked"'], fill=PatternFill("solid", fgColor="FEF3C7"), font=Font(color="92400E", bold=True)),
    )
    ws.conditional_formatting.add(
        f"K2:K{max_row}",
        CellIsRule(operator="equal", formula=['"Not Executed"'], fill=PatternFill("solid", fgColor="F1F5F9"), font=Font(color="475569")),
    )


def build_dashboard(ws, sheet_names):
    ws.merge_cells("A1:H1")
    title = ws["A1"]
    title.value = "NeighborHero Complete QA Testing Suite — Summary Dashboard"
    title.font = Font(name="Calibri", size=16, bold=True, color="FFFFFF")
    title.fill = HEADER_FILL
    title.alignment = Alignment(horizontal="center", vertical="center")
    ws.row_dimensions[1].height = 36

    headers = [
        "Testing Area", "Total Test Cases", "Total Executed",
        "Passed", "Failed", "Blocked", "Not Executed", "Pass Percentage",
    ]
    for col_idx, h in enumerate(headers, 1):
        cell = ws.cell(row=3, column=col_idx, value=h)
        cell.fill = PatternFill("solid", fgColor="0284C7")
        cell.font = Font(name="Calibri", size=11, bold=True, color="FFFFFF")
        cell.alignment = Alignment(horizontal="center", vertical="center")
        cell.border = THIN_BORDER
    ws.row_dimensions[3].height = 26

    for i, sname in enumerate(sheet_names, start=4):
        ws.cell(row=i, column=1, value=sname).font = Font(name="Calibri", size=11, bold=True)
        ws.cell(row=i, column=2, value=f"=COUNTA('{sname}'!A2:A301)")
        ws.cell(row=i, column=3, value=f"=D{i}+E{i}+F{i}")
        ws.cell(row=i, column=4, value=f"=COUNTIF('{sname}'!K2:K301,\"Passed\")")
        ws.cell(row=i, column=5, value=f"=COUNTIF('{sname}'!K2:K301,\"Failed\")")
        ws.cell(row=i, column=6, value=f"=COUNTIF('{sname}'!K2:K301,\"Blocked\")")
        ws.cell(row=i, column=7, value=f"=COUNTIF('{sname}'!K2:K301,\"Not Executed\")")
        pct = ws.cell(row=i, column=8, value=f"=IF(C{i}>0, D{i}/C{i}, 0)")
        pct.number_format = "0.0%"
        for col_idx in range(1, 9):
            c = ws.cell(row=i, column=col_idx)
            c.border = THIN_BORDER
            if col_idx > 1:
                c.alignment = Alignment(horizontal="center", vertical="center")

    total_row = 8
    ws.cell(row=total_row, column=1, value="TOTAL SUITE").font = Font(name="Calibri", size=11, bold=True)
    for col_idx in range(2, 8):
        col_letter = get_column_letter(col_idx)
        c = ws.cell(row=total_row, column=col_idx, value=f"=SUM({col_letter}4:{col_letter}7)")
        c.font = Font(name="Calibri", size=11, bold=True)
        c.alignment = Alignment(horizontal="center", vertical="center")
    tot_pct = ws.cell(row=total_row, column=8, value=f"=IF(C{total_row}>0, D{total_row}/C{total_row}, 0)")
    tot_pct.number_format = "0.0%"
    tot_pct.font = Font(name="Calibri", size=11, bold=True)
    tot_pct.alignment = Alignment(horizontal="center", vertical="center")

    for col_idx in range(1, 9):
        c = ws.cell(row=total_row, column=col_idx)
        c.fill = PatternFill("solid", fgColor="E0F2FE")
        c.border = THIN_BORDER

    widths = [24, 18, 16, 14, 14, 14, 16, 18]
    for col_idx, w in enumerate(widths, 1):
        ws.column_dimensions[get_column_letter(col_idx)].width = w


def main():
    wb = openpyxl.Workbook()
    ws_android = wb.active
    ws_android.title = "Android Appium"
    ws_web = wb.create_sheet("Website Selenium")
    ws_sec = wb.create_sheet("Security Testing")
    ws_load = wb.create_sheet("Load Testing")
    ws_dash = wb.create_sheet("Summary Dashboard")

    android_cases = get_android_cases()
    web_cases = get_website_cases()
    sec_cases = get_security_cases()
    load_cases = get_load_cases()

    populate_sheet(ws_android, android_cases, "testing/reports/android-appium-report.html")
    populate_sheet(ws_web, web_cases, "testing/reports/website-selenium-report.html")
    populate_sheet(ws_sec, sec_cases, "testing/security/reports/security-report.html")
    populate_sheet(ws_load, load_cases, "testing/load-testing/reports/k6-summary.json")

    build_dashboard(ws_dash, ["Android Appium", "Website Selenium", "Security Testing", "Load Testing"])
    wb.move_sheet(ws_dash, offset=-4)  # Keep all 5 sheets accessible; Summary Dashboard first or last
    # Place Summary Dashboard as sheet #5 per prompt order:
    wb.move_sheet(ws_dash, offset=4)

    out_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "NeighborHero_Complete_Testing_Suite.xlsx")
    wb.save(out_path)
    print(
        f"Generated {out_path} -> Android={len(android_cases)}, Web={len(web_cases)}, "
        f"Security={len(sec_cases)}, Load={len(load_cases)}, Total={len(android_cases)+len(web_cases)+len(sec_cases)+len(load_cases)}"
    )


if __name__ == "__main__":
    main()
