"""Add Code3 chat snippet to the final Code2 rules without touching existing policies."""
import sys
from pathlib import Path
src, snippet, dest = map(Path, sys.argv[1:4])
body=src.read_text()
marker="    match /{all=**} {"
assert body.count(marker)==1 and "CHAT_V3_BEGIN" not in body
text=snippet.read_text().rstrip()
dest.write_text(body.replace(marker,text+"\n"+marker,1))
