"""Prepare explicitly supplied Firebase project metadata for the chosen package.
Never print the config or create a Firebase project, billing account or credentials.
"""
from pathlib import Path
import base64
import json
import os
import sys

variant = sys.argv[1]
if variant not in ("debug", "release"):
    raise SystemExit("Expected debug or release")
var = "DAF_FIREBASE_DEBUG_CONFIG_B64" if variant == "debug" else "DAF_FIREBASE_CONFIG_B64"
package = "tm.dafcargo.asia.debug" if variant == "debug" else "tm.dafcargo.asia"
path = Path("app/google-services.json")
raw = os.environ.get(var, "").strip()
if not raw:
    if path.exists():
        raise SystemExit("Unexpected pre-existing Firebase metadata")
    print("No company Firebase metadata supplied; GPS will be disabled.")
    raise SystemExit(0)
try:
    data = base64.b64decode(raw, validate=True)
    parsed = json.loads(data)
    valid = any(
        item.get("client_info", {}).get("android_client_info", {}).get("package_name") == package
        for item in parsed.get("client", [])
    )
    if not valid or not parsed.get("project_info", {}).get("project_id"):
        raise ValueError("package/project mismatch")
except Exception:
    raise SystemExit("Invalid Firebase configuration or wrong Android package") from None
fd = os.open(path, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
with os.fdopen(fd, "wb") as file:
    file.write(data)
print("Company Firebase metadata validated for", package)
