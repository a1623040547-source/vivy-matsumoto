"""Offline review of explicit quantities. Candidates require verification against policy."""
import json,re,sys,unicodedata
from pathlib import Path

UNITS=r'(?:秒钟?|分钟|小时|天|周|个月|年|元|岁|人|次|份|本|个|件|%|(?:seconds?|minutes?|hours?|days?|weeks?|months?|years?|users?|people|units?|items?|seats?|kg|km|mb|gb|usd)\b)'
NUMBER=re.compile(r'(?<![\d.])(?<!\d:)(?:\d{1,2}:[0-5]\d(?!\d)|\d+(?:\.\d+)?[ \t]*'+UNITS+')',re.I)
def quantities(text):
    for line_no,line in enumerate(text.splitlines(),1):
        for match in NUMBER.finditer(unicodedata.normalize('NFKC',line)):
            yield line_no,re.sub(r'\s+','',match.group().lower())

def compare(basis,artifact):
    authorized={value for _,value in quantities(basis)}
    observations=list(quantities(artifact))
    return dict(untraced=[dict(line=n,value=v) for n,v in observations if v not in authorized],
                not_seen=sorted(authorized-{v for _,v in observations}))
if __name__=='__main__':
    print(json.dumps(compare(*(Path(f).read_text() for f in sys.argv[1:])),ensure_ascii=False,indent=2))
