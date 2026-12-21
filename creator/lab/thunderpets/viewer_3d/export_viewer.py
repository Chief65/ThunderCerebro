"""
Exporta configuracion y texturas horneadas de ThunderPets (config.yml)
para el Visor 3D estatico (Three.js) listo para Tebex o GitHub Pages.
"""

import json
import re
import sys
from pathlib import Path
import yaml

SCRIPT_DIR = Path(__file__).resolve().parent
RENDER_PETS_DIR = SCRIPT_DIR.parent / "render_pets"
sys.path.insert(0, str(RENDER_PETS_DIR))

from render_pets import (  # noqa: E402
    MC_ASSETS_BASE,
    build_armor_texture,
    decode_head_texture_url,
    fetch_image,
)

DEFAULT_CONFIG = SCRIPT_DIR.parent / "src" / "main" / "resources" / "config.yml"


def strip_mc_colors(text: str) -> str:
    text = re.sub(r"&#[0-9A-Fa-f]{6}", "", text or "")
    text = re.sub(r"&[0-9A-FK-ORa-fk-or]", "", text)
    return text.strip()


def export_all(config_path: Path, out_dir: Path):
    with open(config_path, "r", encoding="utf-8") as f:
        cfg = yaml.safe_load(f)

    assets_dir = out_dir / "assets"
    assets_dir.mkdir(parents=True, exist_ok=True)
    part_dir = assets_dir / "particles"
    part_dir.mkdir(parents=True, exist_ok=True)

    # Descargar texturas exactas de particulas vanilla (generic_0..7)
    for i in range(8):
        p_img = fetch_image(f"{MC_ASSETS_BASE}/particle/generic_{i}.png", f"particle_generic_{i}.png")
        p_img.save(part_dir / f"generic_{i}.png", format="PNG")

    pets_out = {}
    for pet_id, pet_cfg in cfg.get("pets", {}).items():
        # 1. Head texture (64x64)
        raw_head = pet_cfg.get("head-texture", "")
        head_url = decode_head_texture_url(raw_head)
        head_img = fetch_image(head_url, f"head_{pet_id}.png")
        head_rel = f"assets/{pet_id}_head.png"
        head_img.save(out_dir / head_rel, format="PNG")

        # 2. Chestplate + ArmorTrim baked (64x32)
        armor_rel = None
        if pet_cfg.get("type", "HALF_BODY") == "HALF_BODY":
            chest_cfg = pet_cfg.get("chestplate", {})
            armor_img = build_armor_texture(chest_cfg)
            armor_rel = f"assets/{pet_id}_armor.png"
            armor_img.save(out_dir / armor_rel, format="PNG")

        # 3. Held item (16x16)
        item_rel = None
        main_hand = pet_cfg.get("main-hand")
        if main_hand:
            item_name = main_hand.lower()
            item_img = fetch_image(f"{MC_ASSETS_BASE}/item/{item_name}.png", f"item_{item_name}.png")
            item_rel = f"assets/{pet_id}_item.png"
            item_img.save(out_dir / item_rel, format="PNG")

        pets_out[pet_id] = {
            "id": pet_id,
            "name": strip_mc_colors(pet_cfg.get("name", pet_id)),
            "quality": pet_cfg.get("quality", "LIMITED"),
            "type": pet_cfg.get("type", "HALF_BODY"),
            "isPlayerSkin": raw_head == "PLAYER_SKIN",
            "assets": {
                "head": head_rel,
                "armor": armor_rel,
                "item": item_rel,
            },
            "bobbing": {
                "enabled": bool(pet_cfg.get("bobbing", {}).get("enabled", True)),
                "amplitude": float(pet_cfg.get("bobbing", {}).get("amplitude", 0.10)),
                "speed": float(pet_cfg.get("bobbing", {}).get("speed", 0.07)),
            },
            "particles": {
                "enabled": bool(pet_cfg.get("particles", {}).get("enabled", False)),
                "type": (pet_cfg.get("particles", {}).get("type") or "DUST").upper(),
                "color": pet_cfg.get("particles", {}).get("color") or "#FF6600",
                "count": int(pet_cfg.get("particles", {}).get("count", 1)),
                "intervalTicks": int(pet_cfg.get("particles", {}).get("interval-ticks", 4)),
                "yOffset": float(pet_cfg.get("particles", {}).get("y-offset", 0.15)),
            },
        }

    manifest_path = out_dir / "pets.json"
    with open(manifest_path, "w", encoding="utf-8") as f:
        json.dump(pets_out, f, indent=2, ensure_ascii=False)

    print(f"[OK] Exportadas {len(pets_out)} mascotas -> {manifest_path}")


if __name__ == "__main__":
    export_all(DEFAULT_CONFIG, SCRIPT_DIR)
