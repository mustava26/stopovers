"""Builds venues.json plus thumbnails and photos from tools/venues.csv.
Run from the stopovers folder:   python3 tools/export.py
 - 'photos' column: up to 5 filenames from tools/images/, separated by ;   e.g.  V0011a.jpg;V0011b.png
   The first photo is also the small picture shown in the list.
 - 'website' column: the venue's web address (https:// is added if you forget it).
 - Leave 'id' empty on a new venue and it is filled in for you."""
import csv, datetime, json, re, sys
from pathlib import Path
from PIL import Image, ImageOps

HERE = Path(__file__).parent
ROOT = HERE.parent
REQUIRED = ["id", "name", "type", "address", "county", "postcode", "lat", "lng", "phone", "status"]
MAX_PHOTOS = 5

def main():
    csv_path = HERE / "venues.csv"
    with open(csv_path, encoding="utf-8-sig", newline="") as fh:
        reader = csv.DictReader(fh)
        rows, fields = list(reader), list(reader.fieldnames)
    fixed = []
    # --- upgrade older spreadsheets ---
    if "photos" not in fields:
        if "photo" in fields:
            fields[fields.index("photo")] = "photos"
            for r in rows: r["photos"] = r.pop("photo", "")
        else:
            fields.append("photos")
        fixed.append("column 'photo' is now 'photos' (up to 5 files, separated by ;)")
    if "website" not in fields:
        fields.insert(fields.index("phone") + 1 if "phone" in fields else len(fields), "website")
        fixed.append("added a 'website' column")
    # --- auto-fixes ---
    used = [int(m.group(1)) for r in rows if (m := re.fullmatch(r"V(\d+)", (r.get("id") or "").strip()))]
    nxt = max(used, default=0) + 1
    for r in rows:
        if not (r.get("id") or "").strip() and (r.get("name") or "").strip():
            r["id"] = f"V{nxt:04d}"; nxt += 1; fixed.append(f"{r['name']}: id {r['id']}")
        ph = (r.get("phone") or "").strip()
        if ph.isdigit() and len(ph) == 10 and not ph.startswith("0"):
            r["phone"] = "0" + ph; fixed.append(f"{r.get('name')}: phone {r['phone']}")
    if fixed:
        with open(csv_path, "w", encoding="utf-8", newline="") as fh:
            w = csv.DictWriter(fh, fieldnames=fields, extrasaction="ignore"); w.writeheader(); w.writerows(rows)
        print("Fixed in venues.csv:"); [print("  +", f) for f in fixed]

    errors, seen, venues = [], set(), []
    thumbs, fulls = ROOT / "img" / "thumb", ROOT / "img" / "full"
    thumbs.mkdir(parents=True, exist_ok=True); fulls.mkdir(parents=True, exist_ok=True)
    for n, r in enumerate(rows, start=2):
        r = {k: (v or "").strip() for k, v in r.items() if k}
        if not any(r.values()): continue
        where = f"row {n} ({r.get('id') or '?'})"
        errors += [f"{where}: missing {f}" for f in REQUIRED if not r.get(f)]
        if r.get("id") in seen: errors.append(f"{where}: duplicate id")
        seen.add(r.get("id"))
        if r.get("status") not in ("active", "closed"): errors.append(f"{where}: status must be active or closed")
        try:
            lat, lng = float(r["lat"]), float(r["lng"]); vans = int(r.get("vans") or 0)
        except ValueError:
            errors.append(f"{where}: lat, lng and vans must be numbers"); continue
        if not (49.8 <= lat <= 60.9 and -8.7 <= lng <= 1.8): errors.append(f"{where}: lat/lng outside the UK")
        site = r.get("website", "")
        if site and not re.match(r"https?://", site, re.I): site = "https://" + site
        if " " in site: errors.append(f"{where}: website must not contain spaces")
        v = {"id": r["id"], "name": r["name"], "type": r["type"], "address": r["address"], "county": r["county"],
             "postcode": r["postcode"], "lat": lat, "lng": lng, "phone": r["phone"], "website": site,
             "cost": r.get("cost", ""), "vans": vans,
             "facilities": [f.strip() for f in r.get("facilities", "").split(";") if f.strip()],
             "notes": r.get("notes", ""), "last_verified": r.get("last_verified", ""), "status": r["status"]}
        # clear out old pictures for this venue, then rebuild them
        for old in fulls.glob(f"{r['id']}_*.jpg"): old.unlink()
        (thumbs / f"{r['id']}.jpg").unlink(missing_ok=True)
        names = [x.strip() for x in r.get("photos", "").split(";") if x.strip()]
        if len(names) > MAX_PHOTOS: errors.append(f"{where}: {len(names)} photos listed, the maximum is {MAX_PHOTOS}")
        images = []
        for i, name in enumerate(names[:MAX_PHOTOS], start=1):
            src = HERE / "images" / name
            if not src.exists():
                errors.append(f"{where}: photo {name} not found in tools/images"); continue
            img = ImageOps.exif_transpose(Image.open(src)).convert("RGB")      # also strips GPS/EXIF data
            big = img.copy(); big.thumbnail((1024, 1024)); big.save(fulls / f"{r['id']}_{i}.jpg", quality=80)
            images.append(f"img/full/{r['id']}_{i}.jpg")
            if i == 1:
                ImageOps.fit(img, (200, 200)).save(thumbs / f"{r['id']}.jpg", quality=80)
                v["thumb"] = f"img/thumb/{r['id']}.jpg"
        if images: v["images"] = images
        venues.append(v)
    if errors:
        print("NOT WRITTEN. Please fix:"); [print("  -", e) for e in errors]; sys.exit(1)
    out = ROOT / "venues.json"
    old = json.load(open(out)) if out.exists() else {}
    head = {"schema_version": 1, "data_version": old.get("data_version", 0) + 1,
            "min_app_version": old.get("min_app_version", 1), "updated": datetime.date.today().isoformat()}
    body = ",\n".join("  " + json.dumps(v, ensure_ascii=False, separators=(",", ":")) for v in venues)
    top = ",\n".join(f' "{k}": {json.dumps(x)}' for k, x in head.items())
    out.write_text("{\n" + top + ',\n "venues": [\n' + body + "\n ]\n}\n", encoding="utf-8")
    print(f"OK: {len(venues)} venues, data_version {head['data_version']}, "
          f"{sum('thumb' in v for v in venues)} with photos, {sum(len(v.get('images', [])) for v in venues)} photos in total")

main()
