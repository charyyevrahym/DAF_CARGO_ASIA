"""Reproduce archived GeoNames regression fixtures from an official GeoNames zip.
CC BY 4.0, see app/src/test/resources/geonames/NOTICE.txt. Not bundled in PRIVATE EDITION."""
import gzip
import pathlib
import sys
import unicodedata
import zipfile

COUNTRIES = {"TM", "IR", "TJ", "UZ", "KZ", "KG", "AF", "PK", "CN", "AZ", "TR"}
def main():
    source = pathlib.Path(sys.argv[1])
    target = pathlib.Path(sys.argv[2])
    target.mkdir(parents=True, exist_ok=True)
    groups = {c: [] for c in COUNTRIES}
    with zipfile.ZipFile(source) as archive:
        for line in archive.read("cities15000.txt").decode("utf-8").splitlines():
            v = line.split("\t")
            if v[8] not in groups:
                continue
            assert -90 <= float(v[4]) <= 90 and -180 <= float(v[5]) <= 180
            names = []
            for name in [v[1], v[2]] + v[3].split(","):
                if (name and len(name) <= 100 and "|" not in name and name not in names
                        and any(ch.isalpha() for ch in name)
                        and not any(ch.isalpha() and not any(x in unicodedata.name(ch, "") for x in
                            ("LATIN", "CYRILLIC", "ARABIC", "CJK")) for ch in name)):
                    names.append(name)
            names = list(dict.fromkeys([v[1], v[2]] + names))
            groups[v[8]].append("\t".join([v[0], v[4], v[5], "|".join(names)]))
    for country, lines in sorted(groups.items()):
        (target / (country + ".tsv.gz")).write_bytes(gzip.compress(("\n".join(lines)+"\n").encode(), mtime=0))
        print(country, len(lines))
if __name__ == "__main__":
    main()
