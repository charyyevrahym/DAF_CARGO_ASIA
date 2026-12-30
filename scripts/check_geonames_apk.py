"""Verify the exact packaged city assets: Android decompresses .gz at mergeAssets."""
import gzip
import pathlib
import sys
import zipfile
base=pathlib.Path(__file__).resolve().parents[1]/"app/src/main/assets/geonames"
with zipfile.ZipFile(sys.argv[1]) as apk:
    assert apk.testzip() is None
    for f in base.glob("*.tsv.gz"):
        name=f.name.removesuffix(".gz")
        assert apk.read("assets/geonames/"+name)==gzip.decompress(f.read_bytes()),name
        print(name,"PASS")
    assert apk.read("assets/geonames/NOTICE.txt")==(base/"NOTICE.txt").read_bytes()
    print("All 11 country assets and attribution PASS")
