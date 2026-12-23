"""Prints one line per failed unit test (class, test name, message), so a failure can be read from the log alone."""
import glob
import xml.etree.ElementTree as ET

failed = 0
reports = glob.glob("*/build/test-results/*/*.xml")
for report in sorted(reports):
    for case in ET.parse(report).getroot().iter("testcase"):
        for problem in case.findall("failure") + case.findall("error"):
            failed += 1
            message = " ".join((problem.get("message") or problem.text or "").split())
            print(f"TEST FAILED: {case.get('classname')} > {case.get('name')}: {message[:300]}")
if failed:
    print(f"TEST FAILED: {failed} in total")
elif not reports:
    print("No test reports: the run stopped before any test (look for compile errors above).")
else:
    print("No failed tests in the reports: the failure is elsewhere (look above).")
