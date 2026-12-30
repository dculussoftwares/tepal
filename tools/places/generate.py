#!/usr/bin/env python3
"""Builds app/src/main/assets/places.bin from GeoNames dumps (CC BY 4.0, https://www.geonames.org).

Download into an empty folder of its own, from https://download.geonames.org/export/dump/ :
cities5000.zip, cities1000.zip (unzip both there), admin1CodesASCII.txt and countryInfo.txt. Then run:

    python3 -I tools/places/generate.py <that folder> app/src/main/assets/places.bin

Kept: populated places of cities5000 everywhere, plus cities1000 in India; name, position, region,
country and a rough size. Left out: city districts and places that are gone.

Format, big endian, read by core/places/PlaceLookup.kt. A "text" is a length byte and UTF-8.
    "TPL1"
    u16 country count, each: 2 bytes code, text name
    u16 region count, each: text name
    i32 place count N, then one column after another:
    i32[N] latitude x 100000, i32[N] longitude x 100000, u16[N] country, u16[N] region (65535: none),
    u8[N] size (10 x log10 of the population), text[N] name
"""
import math
import struct
import sys

SKIP = {"PPLX", "PPLQ", "PPLH", "PPLW", "PPLCH"}
# GeoNames spells Indian names with marks ("Manāli") that people there do not write.
PLAIN = {"IN"}
NONE = 0xFFFF


def rows(path):
    with open(path, encoding="utf-8") as file:
        for line in file:
            if not line.startswith("#"):
                yield line.rstrip("\n").split("\t")


def text(value):
    data = value.encode("utf-8")
    while len(data) > 255:
        value = value[:-1]
        data = value.encode("utf-8")
    return bytes([len(data)]) + data


def main(source, target):
    cities = {}
    for name, keep in (("cities5000.txt", lambda row: True), ("cities1000.txt", lambda row: row[8] == "IN")):
        for row in rows(f"{source}/{name}"):
            if keep(row) and row[7] not in SKIP and len(row[8]) == 2:
                cities[int(row[0])] = row

    country_names = {row[0]: row[4] for row in rows(f"{source}/countryInfo.txt")}
    admin = {row[0]: row[2] if row[0][:2] in PLAIN else row[1] for row in rows(f"{source}/admin1CodesASCII.txt")}
    countries = sorted({row[8] for row in cities.values()})
    country_index = {code: i for i, code in enumerate(countries)}
    regions = sorted({admin[key] for row in cities.values() if (key := f"{row[8]}.{row[10]}") in admin})
    region_index = {name: i for i, name in enumerate(regions)}

    # A fixed order, so the same input gives the same file.
    places = [cities[key] for key in sorted(cities)]
    n = len(places)
    out = bytearray(b"TPL1")
    out += struct.pack(">H", len(countries))
    for code in countries:
        out += code.encode("ascii") + text(country_names.get(code, code))
    out += struct.pack(">H", len(regions))
    for name in regions:
        out += text(name)
    out += struct.pack(">i", n)
    out += struct.pack(f">{n}i", *(round(float(row[4]) * 100_000) for row in places))
    out += struct.pack(f">{n}i", *(round(float(row[5]) * 100_000) for row in places))
    out += struct.pack(f">{n}H", *(country_index[row[8]] for row in places))
    out += struct.pack(f">{n}H", *(region_index.get(admin.get(f"{row[8]}.{row[10]}"), NONE) for row in places))
    out += bytes(min(255, round(10 * math.log10(max(1, int(row[14] or 0))))) for row in places)
    for row in places:
        out += text(row[2] if row[8] in PLAIN and row[2] else row[1])
    with open(target, "wb") as file:
        file.write(out)
    print(f"{n} places, {len(regions)} regions, {len(countries)} countries, {len(out)} bytes")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
