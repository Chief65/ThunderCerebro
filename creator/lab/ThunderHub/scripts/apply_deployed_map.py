from __future__ import annotations

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))

from app import db


def main() -> None:
    map_path = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "data" / "deployed_map.json"
    if not map_path.is_file():
        raise SystemExit(f"Mapa no encontrado: {map_path}")

    db.init_db()
    data = json.loads(map_path.read_text(encoding="utf-8"))

    updated = 0
    with db.db_session() as conn:
        rows = conn.execute("SELECT slug FROM plugins").fetchall()
        slugs = [r["slug"] for r in rows]
        for slug in slugs:
            entry = data.get(slug) or data.get(slug.lower()) or {}
            servers = sorted(set(entry.get("servers") or []))
            conn.execute(
                "UPDATE plugins SET deployed_servers = ? WHERE slug = ?",
                (json.dumps(servers), slug),
            )
            updated += 1

        check = conn.execute("SELECT slug, name, deployed_servers FROM plugins ORDER BY name COLLATE NOCASE").fetchall()

    total = len(check)
    used = 0
    pruebas = 0
    survival = 0
    both = 0
    only_pruebas = 0
    only_survival = 0
    unused = 0

    for r in check:
        srvs = set(json.loads(r["deployed_servers"] or "[]"))
        if srvs:
            used += 1
        else:
            unused += 1
        if "pruebas" in srvs:
            pruebas += 1
        if "survival" in srvs:
            survival += 1
        if "pruebas" in srvs and "survival" in srvs:
            both += 1
        elif "pruebas" in srvs:
            only_pruebas += 1
        elif "survival" in srvs:
            only_survival += 1

    print(
        f"MIGRATION_OK updated={updated} total={total} used={used} "
        f"pruebas={pruebas} survival={survival} both={both} "
        f"only_pruebas={only_pruebas} only_survival={only_survival} unused={unused}"
    )


if __name__ == "__main__":
    main()
