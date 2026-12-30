"""Code8 retirement guard: the old GeoNames search assets must not ship.
Prior exact asset verification is preserved in Code7 Git history.
"""
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as apk:
    assert apk.testzip() is None
    assert not any(name.startswith("assets/geonames/") for name in apk.namelist()),"Retired freight assets packaged"
print("Retired GeoNames assets absent: PASS")
