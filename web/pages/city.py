"""The two cities' maps for the site, read from the app's own source, so the site's map is the app's map.

    python3 web/pages/city.py web/site        (make.py runs it too)

Writes city.js: each area with its other names and its line, the water, and the train lines, on a
flat sheet where x grows east and y south, in thousandths of a degree. Positions and outlines are
© OpenStreetMap contributors (ODbL), through Overture Maps; the descriptions are ours.
"""
import json
import math
import re
import sys
from pathlib import Path

CORE = Path(__file__).parents[2] / "core/src/main/kotlin/com/choicky/core/social"
CITIES = {"mumbai": ("Mumbai", "Mumbai.kt"), "delhi_ncr": ("Delhi NCR", "Delhi.kt")}
STRING = r'"((?:[^"\\]|\\.)*)"'
# Named on the map before anyone touches it.
NAMED = {
    "mumbai": ["borivali", "thane", "versova", "juhu", "powai", "bandra", "dadar", "vashi", "fort", "colaba"],
    "delhi_ncr": ["rohini", "north_campus", "cp", "dwarka", "nizamuddin", "hauz_khas", "saket", "noida_18", "cyber_city", "ghaziabad", "faridabad"],
}


def cities():
    catalog, shapes = (CORE / "Catalog.kt").read_text(), (CORE / "MapShapes.kt").read_text()
    out = {}
    for cid, (name, file) in CITIES.items():
        lat, lng = map(float, re.search(rf'City\("{cid}", "[^"]+", ([\d.]+), ([\d.]+)', catalog).groups())
        squash = math.cos(math.radians(lat))

        def at(a, b):
            return round((b - lng) * 1000 * squash, 1), round((lat - a) * 1000, 1)

        def path(points, close):
            xy = [at(*(int(n) / 1000 for n in p.split(","))) for p in points.split()]
            return "M" + "L".join(f"{x:g},{y:g}" for x, y in xy) + ("Z" if close else "")

        areas = []
        for m in re.finditer(rf'Area\("(\w+)", {STRING}, "{cid}", {STRING}, ([\d.]+), ([\d.]+), {STRING}(.*)', (CORE / file).read_text()):
            also = re.search(r"also = listOf\(([^)]*)\)", m[7])
            x, y = at(float(m[4]), float(m[5]))
            areas.append({"id": m[1], "name": m[2], "x": x, "y": y, "line": m[6], "also": re.findall(STRING, also[1]) if also else [], **({"named": 1} if m[1] in NAMED[cid] else {})})
        water, lines = shapes[shapes.index("val water"):shapes.index("val lines")], shapes[shapes.index("val lines"):]
        start = water.index(f'"{cid}" to listOf(')
        rest = [water.find(f'"{o}" to listOf(', start + 1) for o in CITIES if o != cid]
        block = water[start:min([r for r in rest if r > 0], default=len(water))]
        ids = re.findall(rf'TrainLine\("(\w+)", "[^"]+", "{cid}"', (CORE / "World.kt").read_text())
        tracks = [t for i in ids for t in re.findall(rf'"{i}" to\s*"([^"]+)"', lines)]
        assert areas and tracks and not set(NAMED[cid]) - {a["id"] for a in areas}, (cid, len(areas), len(tracks), set(NAMED[cid]) - {a["id"] for a in areas})
        out[cid] = {"name": name, "areas": areas, "water": "".join(path(r, True) for r in re.findall(r'"((?:\d+,\d+ ?)+)"', block)), "lines": "".join(path(t, False) for t in tracks)}
    return out


def write(site: Path):
    data = cities()
    (site / "city.js").write_text(
        "// Written by web/pages/city.py from the app's own source. Map data © OpenStreetMap contributors (ODbL). Don't edit.\n"
        "window.CITY = " + json.dumps(data, ensure_ascii=False, separators=(",", ":")) + ";\n")
    return data


if __name__ == "__main__":
    d = write(Path(sys.argv[1]))
    print({k: (len(v["areas"]), len(v["water"]), len(v["lines"])) for k, v in d.items()})
