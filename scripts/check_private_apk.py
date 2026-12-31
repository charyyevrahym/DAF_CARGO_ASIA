"""Verify retired freight assets not present and required native ABIs remain."""
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as apk:
    names=apk.namelist()
    assert not any(x.startswith("assets/geonames/") for x in names),"Legacy freight asset bundled"
    assert any(x.startswith("lib/arm64-v8a/") and x.endswith(".so") for x in names),"ARM64 libs absent"
    assert any(x.startswith("lib/x86_64/") and x.endswith(".so") for x in names),"x86_64 libs absent"
    retired=[b"Ltm/dafcargo/asia/SearchFilter;",b"Ltm/dafcargo/asia/SourceId;",b"bijack.ir",b"Ltm/dafcargo/asia/BijackClient;",b"Ltm/dafcargo/asia/Providers;",b"Ltm/dafcargo/asia/CompanyImport;"]
    for f in names:
        if f.startswith("classes") and f.endswith(".dex"):
            data=apk.read(f)
            assert not any(x in data for x in retired),"Retired freight integration exists in production DEX"
print("Private APK assets and ABIs PASS")
