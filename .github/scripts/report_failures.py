"""Reports failed tests and Gradle errors as GitHub annotations.

Run logs need a GitHub login; annotations can be read by anyone, also through the API.
Usage: report_failures.py error|warning <gradle output file>
"""
import glob
import sys
import xml.etree.ElementTree as ET

level, log = sys.argv[1], sys.argv[2]


def annotate(title, text):
    text = text.replace('%', '%25').replace('\r', '').replace('\n', ' ')[:1200]
    print(f"::{level} title={title}::{text}")


for f in glob.glob('**/build/test-results/**/*.xml', recursive=True):
    for case in ET.parse(f).getroot().iter('testcase'):
        for bad in list(case.findall('failure')) + list(case.findall('error')):
            lines = [l.strip() for l in (bad.text or '').strip().splitlines()[:10]]
            annotate(f"{case.get('classname')}.{case.get('name')}", (bad.get('message') or '') + ' | ' + ' / '.join(lines))

# Errors that are not failed tests (build, download): Gradle's own explanation.
try:
    out = open(log, errors='replace').read().splitlines()
except OSError:
    out = []
for i, line in enumerate(out):
    if 'What went wrong' in line:
        annotate('Gradle', ' / '.join(l.strip() for l in out[i + 1:i + 12] if l.strip()))
