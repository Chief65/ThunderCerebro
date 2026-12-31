#!/usr/bin/env python3
"""
Importa al storage autocontenido de ThunderHub (data/) los activos reales de ThunderCerebro:
- Plugins custom Java (creator/lab/*/src + resources) + JARs (creator/output/plugins/*.jar) + docs wiki
- Modelos 3D optimizados (creator/output/thunder_weapons + creator/output/bbmodel_batch_2026_12_31)
- Skills activas (.agents/skills/*/SKILL.md + scripts)
- Prototipos del Laboratorio (configs/blueprints clave de creator/lab/)

Es 100% idempotente: puede ejecutarse varias veces sin duplicar registros.
"""
from __future__ import annotations

import hashlib
import json
import os
import re
import shutil
import sys
import time
from pathlib import Path

import yaml

HUB_ROOT = Path(__file__).resolve().parent.parent
CEREBRO_ROOT = HUB_ROOT.parent.parent.parent
sys.path.insert(0, str(HUB_ROOT))

from app import config, db, security, thumb_renderer  # noqa: E402


def parse_plugin_yml(pdir: Path) -> dict:
    for cand in (pdir / "resources" / "plugin.yml", pdir / "src" / "main" / "resources" / "plugin.yml"):
        if cand.is_file():
            try:
                return yaml.safe_load(cand.read_text(encoding="utf-8", errors="replace")) or {}
            except Exception:
                return {}
    return {}


def infer_plugin_category(name: str) -> str:
    low = name.lower()
    if any(k in low for k in ("forge", "boss", "raid", "dungeon", "shield", "koth", "combat", "living")):
        return "Combate & RPG"
    if any(k in low for k in ("home", "rtp", "spawn", "login", "link", "tutorial", "guide", "holo", "menu", "atlas")):
        return "Core & UX"
    if any(k in low for k in ("cosmetic", "pet", "mount", "animation", "crate", "drop", "chat", "cinematic", "blockparty", "camp", "crop")):
        return "Contenido & LiveOps"
    if any(k in low for k in ("job", "level", "rank", "mining", "event")):
        return "Progresion"
    return "Utilidades"


def seed_plugins(conn) -> int:
    lab_root = CEREBRO_ROOT / "creator" / "lab"
    jars_root = CEREBRO_ROOT / "creator" / "output" / "plugins"
    wiki_entities = CEREBRO_ROOT / "wiki" / "entities"
    now = int(time.time())
    count = 0

    all_jars = list(jars_root.glob("*.jar")) if jars_root.is_dir() else []

    for d in sorted(lab_root.iterdir()):
        if not d.is_dir() or d.name == "ThunderHub":
            continue
        if not (d / "src").is_dir():
            continue

        slug = security.sanitize_slug(d.name)
        pyml = parse_plugin_yml(d)
        name = str(pyml.get("name") or d.name)
        version = str(pyml.get("version") or "1.0.0")
        main_class = str(pyml.get("main") or "")
        desc = str(pyml.get("description") or f"Plugin custom de ThunderMC ({name}) para Paper 1.21.11.")
        deps = list(pyml.get("depend") or []) + list(pyml.get("softdepend") or [])
        cmds = list((pyml.get("commands") or {}).keys()) if isinstance(pyml.get("commands"), dict) else []
        perms = list((pyml.get("permissions") or {}).keys()) if isinstance(pyml.get("permissions"), dict) else []
        cat = infer_plugin_category(name)

        pdir = config.PLUGINS_DIR / slug
        code_dir = pdir / "code"
        docs_dir = pdir / "docs"
        code_dir.mkdir(parents=True, exist_ok=True)
        docs_dir.mkdir(parents=True, exist_ok=True)

        # Copiar src/ y resources/ (sin bin/target/build)
        for sub in ("src", "resources"):
            src_sub = d / sub
            if src_sub.is_dir():
                for fp in src_sub.rglob("*"):
                    if fp.is_file() and fp.stat().st_size <= 512 * 1024:
                        rel = fp.relative_to(d)
                        dst = code_dir / rel
                        dst.parent.mkdir(parents=True, exist_ok=True)
                        shutil.copy2(fp, dst)

        # Generar doc GitBook principal + importar wiki si existe
        cmd_rows = "\n".join(f"| `/{c}` | Comando registrado en `plugin.yml` |" for c in cmds) or "| — | Sin comandos declarados en `plugin.yml` |"
        dep_str = ", ".join(f"`{x}`" for x in deps) if deps else "Ninguna (standalone)"
        overview_md = (
            f"# {name}\n\n{desc}\n\n"
            f"## Ficha Tecnica\n\n"
            f"| Campo | Valor |\n| --- | --- |\n"
            f"| **Version** | `{version}` |\n"
            f"| **API** | Paper `1.21.11` (Java 21) |\n"
            f"| **Categoria** | {cat} |\n"
            f"| **Main Class** | `{main_class or 'N/A'}` |\n"
            f"| **Dependencias** | {dep_str} |\n\n"
            f"## Comandos\n\n| Comando | Detalle |\n| --- | --- |\n{cmd_rows}\n"
        )
        (docs_dir / "01-overview.md").write_text(overview_md, encoding="utf-8", newline="\n")

        # Buscar nota wiki o README del plugin
        for md_cand in [d / "README.md", *list(wiki_entities.rglob(f"*{slug.replace('_', '')}*.md"))]:
            if md_cand.is_file():
                (docs_dir / f"02-{md_cand.name}").write_text(md_cand.read_text(encoding="utf-8", errors="replace"), encoding="utf-8", newline="\n")
                break

        conn.execute(
            """
            INSERT INTO plugins (slug, name, version, mc_version, category, status, description, main_class, dependencies, commands_json, permissions_json, updated_at, updated_by)
            VALUES (?, ?, ?, '1.21.11', ?, 'active', ?, ?, ?, ?, ?, ?, 'seed_cerebro')
            ON CONFLICT(slug) DO UPDATE SET
                name=excluded.name, version=excluded.version, category=excluded.category,
                description=excluded.description, main_class=excluded.main_class,
                dependencies=excluded.dependencies, commands_json=excluded.commands_json,
                permissions_json=excluded.permissions_json, updated_at=excluded.updated_at
            """,
            (slug, name, version, cat, desc, main_class, json.dumps(deps), json.dumps(cmds), json.dumps(perms), now),
        )

        # Asociar JAR(s) compilados si existen
        norm = slug.replace("_", "")
        matching_jars = [j for j in all_jars if j.stem.lower().replace("_", "").replace("-", "").startswith(norm)]
        for jp in matching_jars:
            raw = jp.read_bytes()
            sha = hashlib.sha256(raw).hexdigest()
            exists = conn.execute("SELECT id FROM plugin_releases WHERE plugin_slug=? AND sha256=?", (slug, sha)).fetchone()
            if not exists:
                bdir = config.BUILDS_DIR / slug
                bdir.mkdir(parents=True, exist_ok=True)
                shutil.copy2(jp, bdir / jp.name)
                m = re.search(r"-(\d+\.\d+(?:\.\d+)?)", jp.stem)
                rver = m.group(1) if m else version
                conn.execute(
                    """
                    INSERT INTO plugin_releases (plugin_slug, version, filename, sha256, size_bytes, changelog, uploaded_by, created_at)
                    VALUES (?, ?, ?, ?, ?, 'Importado desde creator/output/plugins', 'seed_cerebro', ?)
                    """,
                    (slug, rver, jp.name, sha, len(raw), int(jp.stat().st_mtime)),
                )
        count += 1
    return count


def seed_models(conn) -> int:
    now = int(time.time())
    count = 0

    # 1. Storm Breaker (creator/output/thunder_weapons)
    sb_root = CEREBRO_ROOT / "creator" / "output" / "thunder_weapons"
    if (sb_root / "models" / "item" / "storm_breaker.json").is_file():
        slug = "storm_breaker"
        mdir = config.MODELS_DIR / slug
        if mdir.exists():
            shutil.rmtree(mdir)
        shutil.copytree(sb_root, mdir / "itemsadder" / "thunder_weapons")
        size = sum(p.stat().st_size for p in mdir.rglob("*") if p.is_file())
        texs = [str(p.relative_to(mdir)).replace("\\", "/") for p in mdir.rglob("*.png")]
        conn.execute(
            """
            INSERT OR REPLACE INTO models (slug, name, target, namespace, material, command, category, bones, cubes, animations_json, size_bytes, source_format, model_file, textures_json, notes, created_at, created_by)
            VALUES (?, 'Storm Breaker', 'itemsadder', 'thunder_weapons', 'NETHERITE_AXE', '/iaget thunder_weapons:storm_breaker', 'ItemsAdder 3D', 1, 12, '["vfx_4frames"]', ?, 'java_block', 'itemsadder/thunder_weapons/models/item/storm_breaker.json', ?, 'Hacha 3D con capa VFX animada (4 frames, frametime: 2)', ?, 'seed_cerebro')
            """,
            (slug, size, json.dumps(texs), now),
        )
        count += 1

    # 2. Lote optimizado bbmodel_batch_2026_12_31
    batch = CEREBRO_ROOT / "creator" / "output" / "bbmodel_batch_2026_12_31"
    rep_file = batch / "pipeline_report.json"
    if rep_file.is_file():
        manifest = json.loads(rep_file.read_text(encoding="utf-8"))
        ns = manifest.get("namespace", "thunder_weapons")
        meg_folder = manifest.get("meg_folder", "thunder_assets")
        for r in manifest.get("reports", []):
            slug = r["slug"]
            if r["target"] == "modelengine":
                src_bb = batch / "modelengine" / meg_folder / f"{slug}.bbmodel"
                if not src_bb.is_file():
                    continue
                mdir = config.MODELS_DIR / slug
                if mdir.exists():
                    shutil.rmtree(mdir)
                dst = mdir / "modelengine" / "blueprints" / f"{slug}.bbmodel"
                dst.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(src_bb, dst)
                pct = round((1.0 - r["out_bytes"] / max(1, r["source_bytes"])) * 100.0, 1)
                conn.execute(
                    """
                    INSERT OR REPLACE INTO models (slug, name, target, namespace, material, command, category, bones, cubes, animations_json, size_bytes, source_format, model_file, textures_json, notes, created_at, created_by)
                    VALUES (?, ?, 'modelengine', 'modelengine', '', ?, 'ModelEngine R4', ?, ?, ?, ?, 'bbmodel_4.10', ?, '[]', ?, ?, 'seed_cerebro')
                    """,
                    (
                        slug,
                        " ".join(w.capitalize() for w in slug.split("_")),
                        f"/meg summon {slug}",
                        r["bones"],
                        r["elements"],
                        json.dumps(r.get("animations", [])),
                        r["out_bytes"],
                        f"modelengine/blueprints/{slug}.bbmodel",
                        f"Optimizado -{pct}% ({r['source_bytes']:,} B -> {r['out_bytes']:,} B)",
                        now,
                    ),
                )
                count += 1
            else:
                ia_src = batch / "itemsadder" / ns
                for it in r.get("items", []):
                    is_slug = it["item_id"]
                    mdir = config.MODELS_DIR / is_slug
                    if mdir.exists():
                        shutil.rmtree(mdir)
                    dst_ia = mdir / "itemsadder" / ns
                    (dst_ia / "models" / "item").mkdir(parents=True, exist_ok=True)
                    (dst_ia / "textures" / "item").mkdir(parents=True, exist_ok=True)
                    (dst_ia / "configs").mkdir(parents=True, exist_ok=True)

                    # Copiar modelo (y padre si es variante), textura(s) y config
                    for mname in ({f"{is_slug}.json", f"{slug}.json"}):
                        mf = ia_src / "models" / "item" / mname
                        if mf.is_file():
                            shutil.copy2(mf, dst_ia / "models" / "item" / mname)
                    for tf in (ia_src / "textures" / "item").glob(f"{is_slug}*"):
                        shutil.copy2(tf, dst_ia / "textures" / "item" / tf.name)
                    if not list((dst_ia / "textures" / "item").glob("*.png")):
                        for tf in (ia_src / "textures" / "item").glob(f"{slug}*"):
                            shutil.copy2(tf, dst_ia / "textures" / "item" / tf.name)
                    cf = ia_src / "configs" / f"{slug}.yml"
                    if cf.is_file():
                        shutil.copy2(cf, dst_ia / "configs" / cf.name)

                    size = sum(p.stat().st_size for p in mdir.rglob("*") if p.is_file())
                    texs = [str(p.relative_to(mdir)).replace("\\", "/") for p in mdir.rglob("*.png")]
                    conn.execute(
                        """
                        INSERT OR REPLACE INTO models (slug, name, target, namespace, material, command, category, bones, cubes, animations_json, size_bytes, source_format, model_file, textures_json, notes, created_at, created_by)
                        VALUES (?, ?, 'itemsadder', ?, ?, ?, 'ItemsAdder 3D', 1, ?, '[]', ?, 'java_json', ?, ?, ?, ?, 'seed_cerebro')
                        """,
                        (
                            is_slug,
                            " ".join(w.capitalize() for w in is_slug.split("_")),
                            ns,
                            it["material"],
                            f"/iaget {ns}:{is_slug}",
                            r["elements"],
                            size,
                            f"itemsadder/{ns}/models/item/{is_slug}.json",
                            json.dumps(texs),
                            f"Convertido desde {r['source_file']} ({r['reason']})",
                            now,
                        ),
                    )
                    count += 1
    return count


def seed_skills(conn) -> int:
    skills_root = CEREBRO_ROOT / ".agents" / "skills"
    now = int(time.time())
    count = 0

    def infer_skill_cat(slug: str) -> str:
        if "thundermc" in slug or slug in ("analisisdelmes", "deluxemenus-builder", "startupfabio", "startuppruebas", "startupsurvival", "update-migration-survival"):
            return "ThunderMC"
        if slug.startswith("obsidian") or slug in ("cerebro-digital", "cierre-sesion"):
            return "Obsidian & PKM"
        if slug in ("modo-estudio", "modo-productivo", "active-recall", "generador-ejercicios"):
            return "Productividad"
        return "Ingenieria & Studio"

    for d in sorted(skills_root.iterdir()):
        if not d.is_dir():
            continue
        sfile = d / "SKILL.md"
        if not sfile.is_file():
            continue
        raw = sfile.read_text(encoding="utf-8", errors="replace")
        slug = security.sanitize_slug(d.name)
        name = d.name
        desc = ""
        m = re.match(r"^---\s*\n([\s\S]*?)\n---", raw)
        if m:
            try:
                fm = yaml.safe_load(m.group(1)) or {}
                name = str(fm.get("name") or d.name)
                desc = str(fm.get("description") or "").strip()
            except Exception:
                pass
        cat = infer_skill_cat(d.name)
        has_scripts = 1 if (d / "scripts").is_dir() else 0

        dst = config.SKILLS_DIR / slug
        dst.mkdir(parents=True, exist_ok=True)
        shutil.copy2(sfile, dst / "SKILL.md")
        if (d / "scripts").is_dir():
            for sp in (d / "scripts").rglob("*"):
                if sp.is_file() and sp.stat().st_size <= 512 * 1024:
                    rel = sp.relative_to(d)
                    out_p = dst / rel
                    out_p.parent.mkdir(parents=True, exist_ok=True)
                    shutil.copy2(sp, out_p)

        conn.execute(
            """
            INSERT OR REPLACE INTO skills (slug, name, category, description, triggers, has_scripts, updated_at, updated_by)
            VALUES (?, ?, ?, ?, '', ?, ?, 'seed_cerebro')
            """,
            (slug, name, cat, desc[:600], has_scripts, now),
        )
        count += 1
    return count


def seed_lab(conn) -> int:
    now = int(time.time())
    # Sembrar 3 proyectos utiles de arranque desde creator/lab
    seeds = [
        ("survival_translator", "Suite Auditoria Survival", "tooling", "Scripts Python de solo lectura para auditar Survival, migracion y Resource Pack.", CEREBRO_ROOT / "creator" / "lab" / "survival_translator"),
        ("bedrock_converter", "Conversor ItemsAdder -> Bedrock", "tooling", "Conversor Python .mcpack + custom_mappings Geyser para ItemsAdder 4.0.18.", CEREBRO_ROOT / "creator" / "lab" / "bedrock_converter"),
        ("prototipo_armas_update", "Prototipo Armas Update 1.21.11", "prototype", "Workspace listo para disenar nuevas armas ItemsAdder, lore y configs YAML.", None),
    ]
    count = 0
    for slug, name, kind, desc, src_dir in seeds:
        pdir = config.LAB_DIR / slug
        pdir.mkdir(parents=True, exist_ok=True)
        if src_dir and src_dir.is_dir():
            for fp in src_dir.rglob("*"):
                if fp.is_file() and fp.suffix.lower() in config.ALLOWED_TEXT_EXTS and fp.stat().st_size <= 512 * 1024 and "__pycache__" not in fp.parts:
                    rel = fp.relative_to(src_dir)
                    dst = pdir / rel
                    dst.parent.mkdir(parents=True, exist_ok=True)
                    shutil.copy2(fp, dst)
        else:
            (pdir / "README.md").write_text(f"# {name}\n\n{desc}\n", encoding="utf-8", newline="\n")
            (pdir / "configs").mkdir(exist_ok=True)
            (pdir / "configs" / "ejemplo_arma.yml").write_text(
                "info:\n  namespace: thunder_weapons\nitems:\n  espada_tormenta:\n    display_name: \"&#FEEB00&lEspada de la Tormenta\"\n    resource:\n      material: NETHERITE_SWORD\n      generate: false\n      model_path: item/espada_tormenta\n",
                encoding="utf-8",
                newline="\n",
            )
        conn.execute(
            """
            INSERT OR IGNORE INTO lab_projects (slug, name, kind, status, description, created_at, updated_at, created_by)
            VALUES (?, ?, ?, 'active', ?, ?, ?, 'seed_cerebro')
            """,
            (slug, name, kind, desc, now, now),
        )
        count += 1
    return count


def main() -> None:
    db.init_db()
    with db.db_session() as conn:
        p_cnt = seed_plugins(conn)
        m_cnt = seed_models(conn)
        s_cnt = seed_skills(conn)
        l_cnt = seed_lab(conn)
        for row in conn.execute("SELECT slug, model_file, target, textures_json FROM models").fetchall():
            try:
                thumb_renderer.generate_and_cache_thumb(
                    config.MODELS_DIR / row["slug"],
                    row["model_file"],
                    row["target"],
                    json.loads(row["textures_json"] or "[]"),
                    config.MODELS_DIR,
                )
            except Exception:
                pass
    print(f"Seed completado -> Plugins: {p_cnt} | Modelos 3D: {m_cnt} | Skills: {s_cnt} | Lab: {l_cnt}")


if __name__ == "__main__":
    main()
