#!/usr/bin/env python3
"""Compile the synthetic public fixture into the offline demo."""
import json
from pathlib import Path
root = Path(__file__).resolve().parent.parent
doc = json.loads((root/"samples/demo-timetable.json").read_text(encoding="utf-8"))
assert doc["sourceFile"] == "demo-timetable.xls"
assert "虚构" in doc["term"]["titleLines"][0]
out = root/"demo-web/data.js"
out.write_text("window.SCHEDULE_JSON = "+json.dumps(doc,ensure_ascii=False,separators=(",",":"))+";\n",encoding="utf-8")
print("demo data written:",out)
