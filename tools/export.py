"""Builds venues.json and thumbnails from venues.csv.
Run from anywhere:  python tools/export.py     (needs:  pip install pillow)
Put each venue's photo in tools/images/ and write its filename in the 'photo' column.
Venues with a photo get a 'thumb' entry in venues.json; venues without one don't."""
import csv, json, re, sys
from pathlib import Path
from PIL import Image, ImageOps

HERE = Path(__file__).parent
ROOT = HERE.parent
REQUIRED = ["id", "name", "type", "address", "county", "postcode", "lat", "lng", "phone", "status"]

def main():
    csv_path = HERE / "venues.csv"
    with open(csv_path, encoding="utf-8-sig", newline="") as fh:
        reader = csv.DictReader(fh)
        rows, fields = list(reader), reader.fieldnames
    # --- auto-fixes, saved back to venues.csv ---
    used = [int(m.group(1)) for r in rows if (m := re.fullmatch(r"V(\d+)", (r.get("id") or "").strip()))]
    nxt, fixed = max(used, default=0) + 1, []
    for r in rows:
        if not (r.get("id") or "").strip() and (r.get("name") or "").strip():
            r["id"] = f"V{nxt:04d}"; nxt += 1; fixed.append(f"{r['name']}: id {r['id']}")
        ph = (r.get("phone") or "").strip()
        if ph.isdigit() and len(ph) == 10 and not ph.startswith("0"):   # spreadsheet dropped the leading 0
            r["phone"] = "0" + ph; fixed.append(f"{r.get('name')}: phone {r['phone']}")
    if fixed:
        with open(csv_path, "w", encoding="utf-8", newline="") as fh:
            w = csv.DictWriter(fh, fieldnames=fields, extrasaction="ignore"); w.writeheader(); w.writerows(rows)
        print("Fixed in venues.csv:"); [print("  +", f) for f in fixed]
    errors, seen, venues = [], set(), []
    thumbs = ROOT / "img" / "thumb"
    thumbs.mkdir(parents=True, exist_ok=True)
    for n, r in enumerate(rows, start=2):
        r = {k: (v or "").strip() for k, v in r.items() if k}
        if not any(r.values()): continue            # skip empty rows
        where = f"row {n} ({r.get('id') or '?'})"
        errors += [f"{where}: missing {f}" for f in REQUIRED if not r.get(f)]
        if r.get("id") in seen: errors.append(f"{where}: duplicate id")
        seen.add(r.get("id"))
        if r.get("status") not in ("active", "closed"): errors.append(f"{where}: status must be active or closed")
        try:
            lat, lng = float(r["lat"]), float(r["lng"])
            vans = int(r.get("vans") or 0)
        except ValueError:
            errors.append(f"{where}: lat, lng and vans must be numbers"); continue
        if not (49.8 <= lat <= 60.9 and -8.7 <= lng <= 1.8): errors.append(f"{where}: lat/lng outside the UK")
        v = {"id": r["id"], "name": r["name"], "type": r["type"], "address": r["address"],
             "county": r["county"], "postcode": r["postcode"], "lat": lat, "lng": lng,
             "phone": r["phone"], "cost": r.get("cost", ""), "vans": vans,
             "facilities": [f.strip() for f in r.get("facilities", "").split(";") if f.strip()],
             "notes": r.get("notes", ""), "last_verified": r.get("last_verified", ""), "status": r["status"]}
        if r.get("photo"):
            src = HERE / "images" / r["photo"]
            if not src.exists():
                errors.append(f"{where}: photo {r['photo']} not found in tools/images")
            else:
                img = ImageOps.exif_transpose(Image.open(src)).convert("RGB")   # also strips EXIF/GPS
                ImageOps.fit(img, (200, 200)).save(thumbs / f"{r['id']}.jpg", quality=80)
                v["thumb"] = f"img/thumb/{r['id']}.jpg"        # <- marks the venue as having a thumbnail
        venues.append(v)
    if errors:
        print("NOT WRITTEN. Please fix:"); [print("  -", e) for e in errors]; sys.exit(1)
    out = ROOT / "venues.json"
    old = json.load(open(out)) if out.exists() else {}
    head = {"schema_version": 1, "data_version": old.get("data_version", 0) + 1,
            "min_app_version": old.get("min_app_version", 1), "updated": __import__("datetime").date.today().isoformat()}
    body = ",\n".join("  " + json.dumps(v, ensure_ascii=False, separators=(",", ":")) for v in venues)
    top = ",\n".join(f' "{k}": {json.dumps(x)}' for k, x in head.items())
    out.write_text("{\n" + top + ',\n "venues": [\n' + body + "\n ]\n}\n", encoding="utf-8")
    print(f"OK: {len(venues)} venues, data_version {head['data_version']}, "
          f"{sum('thumb' in v for v in venues)} thumbnails")

main()
