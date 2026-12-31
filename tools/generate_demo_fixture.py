#!/usr/bin/env python3
"""Generate wholly fictional timetable fixtures (requires xlwt and openpyxl).

Never include real student, instructor, school, location or timetable records.
The intentionally unusual layout exercises repeated cells, merged cells, multiple
blocks, odd/even weeks, disjoint weeks, missing rooms and one/three/six periods.
"""
from collections import defaultdict
from pathlib import Path
import json
import re
import shutil

import xlwt
from openpyxl import Workbook
from openpyxl.styles import Alignment, Font

ROOT = Path(__file__).resolve().parent.parent
TEST = ROOT / "CourseTableApp/app/src/test/resources"
SAMPLES = ROOT / "samples"
WEB = ROOT / "demo-web"
WEEKDAYS = ["星期" + x for x in "一二三四五六日"]
TITLE = "2027春季虚构教学课表（演示）"
INFO = "姓名：示例学生  院系：虚构学院  班级：演示班"
START = "2027-03-01"
COMMENT = "本课表完全虚构，仅用于解析器测试及网页演示。"
COURSES = {
    "A": ("星图绘制", "示例导师甲", "演示楼A101"),
    "B": ("古籍整理", "示例导师乙", "演示楼A102"),
    "C": ("云端工坊", "示例导师丙", "演示楼A103"),
    "D": ("观察实践", "示例导师丁", "演示楼B201"),
    "E": ("逻辑训练", "示例导师戊", "演示楼B202"),
    "F": ("星象实验", "示例导师己", "演示楼B203"),
    "G": ("语言研习", "示例导师庚", "演示楼C301"),
    "H": ("绘画基础", "示例导师辛", "演示楼C302"),
    "I": ("创意写作", "示例导师壬", ""),
    "J": ("数字档案", "示例导师癸", "演示楼C303"),
}
# (course, weekday, first slot, span, week expression)
PATTERN = [
    ("A", 0, 1, 2, "1-6,8-18"), ("A", 2, 5, 2, "1-6,8-18"),
    ("B", 0, 3, 2, "2-18(双)"), ("B", 4, 7, 2, "2-18(双)"),
    ("C", 0, 3, 2, "1-17(单)"), ("C", 4, 7, 2, "1-17(单)"),
    ("D", 1, 3, 6, "14"), ("D", 3, 1, 4, "14"),
    ("E", 2, 1, 2, "1-18"), ("E", 4, 1, 2, "1-18"),
    ("F", 1, 1, 2, "1-18"), ("F", 3, 5, 2, "1-18"), ("F", 1, 10, 1, "16"),
    ("G", 3, 3, 2, "1-10"), ("G", 4, 3, 2, "1-10"), ("G", 2, 7, 3, "16"),
    ("H", 1, 3, 2, "1-12"), ("H", 3, 8, 2, "3,9,12"),
    ("I", 0, 7, 2, "3,8,13"),
    ("J", 2, 3, 2, "1-18"), ("J", 4, 5, 2, "1-18"),
]

def weeks(expression):
    result = set()
    for token in expression.split(","):
        match = re.fullmatch(r"(\d+)(?:-(\d+)(?:\(([单双])\))?)?", token)
        assert match, token
        a, b, parity = match.groups()
        result.update(w for w in range(int(a), int(b or a)+1)
                      if parity is None or w % 2 == (parity == "单"))
    return sorted(result)

entries = []
grid = defaultdict(list)
for course, day, slot, span, expression in PATTERN:
    name, teacher, room = COURSES[course]
    annotation = f"【{expression}周】"
    raw = "\n".join(filter(None, (name, teacher+annotation, room)))
    entries.append(dict(day=day, name=name, teacher=teacher, weeksText=annotation,
                        weeks=weeks(expression), weeksUnparsed=None, room=room,
                        startSlot=slot, slotSpan=span, raw=raw))
    for n in range(slot, slot+span):
        grid[(4+n-1, day+1)].append(raw)
entries.sort(key=lambda e: (e["day"], e["startSlot"], e["slotSpan"], e["name"]))
assert len(entries) == 21
for folder in (TEST, SAMPLES, WEB/"samples", WEB/"data"):
    folder.mkdir(parents=True, exist_ok=True)

# The first row is blank; title and student-info spans are merged. One lesson is
# genuinely merged; others have repeated text or two separate blocks per cell.
xls = xlwt.Workbook(encoding="utf-8")
sheet = xls.add_sheet("skb")
wrap = xlwt.easyxf("alignment: wrap on, vert top")
sheet.write_merge(1,1,0,2,TITLE,wrap)
sheet.write_merge(2,2,1,7,INFO,wrap)
xlsx = Workbook()
modern = xlsx.active
modern.title = "skb"
modern.merge_cells("A2:C2"); modern["A2"] = TITLE
modern.merge_cells("B3:H3"); modern["B3"] = INFO
values = {(3,0): "节次", **{(3,i+1): day for i,day in enumerate(WEEKDAYS)}}
values.update({(3+slot,0):str(slot) for slot in range(1,13)})
values.update({k:"\n\n".join(v) for k,v in grid.items()})
values[(16,0)] = "备注"
values[(16,1)] = COMMENT
merged_slots = {(4,1),(5,1)}
sheet.write_merge(4,5,1,1,values[(4,1)],wrap)
modern.merge_cells("B5:B6"); modern["B5"] = values[(4,1)]
for (r,c),value in values.items():
    if (r,c) in merged_slots:
        continue
    sheet.write(r,c,value,wrap)
    modern.cell(r+1,c+1,value).alignment = Alignment(wrap_text=True,vertical="top")
for col in range(1,8):
    modern.column_dimensions[chr(65+col)].width = 25
    sheet.col(col).width = 25*256
for row in range(4,16):
    modern.row_dimensions[row+1].height = 45
    sheet.row(row).height_mismatch = True
    sheet.row(row).height = 900
modern["A2"].font=Font(bold=True)
xlsx.properties.creator = "Synthetic fixture"
xlsx.properties.lastModifiedBy = "Synthetic fixture"
xls.save(str(TEST/"sample_original.xls"))
xlsx.save(TEST/"sample_original.xlsx")
shutil.copyfile(TEST/"sample_original.xls", SAMPLES/"demo-timetable.xls")
shutil.copyfile(TEST/"sample_original.xlsx", SAMPLES/"demo-timetable.xlsx")
shutil.copyfile(TEST/"sample_original.xlsx", WEB/"samples/demo-timetable.xlsx")

time_pairs=[("1-2节","8:20-10:00","8:20-10:00"),
            ("3-4节","10:20-12:00","10:20-12:00"),
            ("5-6节","1:20-3:00","13:20-15:00"),
            ("7-8节","3:20-5:00","15:20-17:00"),
            ("9-10节","6:00-7:30","18:00-19:30")]
doc=dict(formatVersion=1,sourceFile="demo-timetable.xls",
         term=dict(titleLines=[TITLE,INFO],week1Monday=START,weekCount=18,comment=COMMENT),
         weekdayNames=WEEKDAYS,timeSlots=[dict(slot=n,label=f"第{n}节") for n in range(1,13)],
         timePairs=[dict(label=l,time12h=t,time24h=u) for l,t,u in time_pairs],entries=entries)
compact=json.dumps(doc,ensure_ascii=False,indent=1)+"\n"
for path in (TEST/"sample_canonical.json", SAMPLES/"demo-timetable.json", WEB/"data/schedule.json"):
    path.write_text(compact,encoding="utf-8")
(WEB/"data.js").write_text("window.SCHEDULE_JSON = "+json.dumps(doc,ensure_ascii=False,separators=(",",":"))+";\n",encoding="utf-8")
print("Generated 21 fictional records, two workbook formats and matching web fixtures.")
