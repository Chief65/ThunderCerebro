import glob
import os
import re
import shutil

SRC_PACKS = os.path.join(
    "creator", "lab", "packs_staging", "CubossFrosty_clean", "plugins", "MythicMobs - For ItemsAdder", "packs"
)
OUT_PACKS = os.path.join("creator", "output", "cuboss_frosty_fixed", "packs")


def fix_yaml_content(txt: str, fname: str) -> str:
    # 1. Partículas 1.21.11
    txt = re.sub(r"p=sculk([;}\s])", r"p=sculk_soul\1", txt)
    txt = txt.replace("p=entity.player.attack.sweep", "p=sweep_attack")
    txt = txt.replace("p=block_break", "p=block")

    # 2. Escala y variables para MythicMobs Free
    is_boss_mob = "MobsFile-Frosty_Cuboss.yml" in fname
    scale_val = "1.5" if is_boss_mob else "1.0"

    # FrameTime específico por bloque en MobsFile-Frosty_Cuboss.yml (1f, 2f, 3f)
    if is_boss_mob:
        for ft in (1, 2, 3):
            marker = f"xVFX-particle-cuboss_frosty-frost_breathing_{ft}f:"
            if marker in txt:
                start = txt.index(marker)
                next_idx = txt.find("\nxVFX-", start + len(marker))
                end = next_idx if next_idx != -1 else len(txt)
                block = txt[start:end]
                for step in range(1, 9):
                    block = block.replace(f'"<caster.var.FrameTime>*{step}"', str(ft * step))
                txt = txt[:start] + block + txt[end:]

        # warning-circle.bbmodel no existe en Cuboss-Frosty (1).zip -> usar warning-rectangle + partículas
        txt = txt.replace(
            "  - model{mid=warning-circle;scale=12} @self ~onSpawn",
            "  - model{mid=warning-rectangle;scale=6} @self ~onSpawn\n  - effect:particlering{particle=snowflake;radius=6;points=24;amount=2} @self ~onSpawn",
        )
        # Evitar que VisibleByDefault: false oculte el mob/BossBar antes del showEntity
        txt = txt.replace("    VisibleByDefault: false\n", "    VisibleByDefault: true\n")

    expr_map = {
        '"<caster.var.modelScaled>*0.3"': "0.45" if is_boss_mob else "0.3",
        '"<caster.var.modelScaled>*2"': "3" if is_boss_mob else "2",
        '"<caster.var.modelScaled>*3"': "4.5" if is_boss_mob else "3",
        "<caster.var.modelScaled>": scale_val,
        "(2.25*<caster.var.modelScaled>)": "3.375" if is_boss_mob else "2.25",
        '"5*20"': "100",
        '"20"': "20",
        '"15"': "15",
        '"60"': "60",
        '"100"': "100",
        '"<random.100to150>"': "125",
        "<random.5to8>": "6",
        "<random.3to5>": "4",
        "<random.3to4>": "3",
        "<random.1to2>": "1",
        "<random.5to10>": "7",
        "<random.4to10>": "6",
        "<random.float.-5to5>": "0",
        "<random.float.-9to9>": "0",
        "<random.float.-1to1>": "0",
        "<random.float.-2to2>": "1",
        "<random.float.-3to3>": "-1.5",
        "<random.float.0.8to1.5>": "1.1",
        "<random.float.0.5to1>": "0.75",
        "<random.float.0.6to1.8>": "1.2",
        "<random.float.1to3>": "2.0",
        "RandomFloat{1.0 to 1.0}": "1.0",
        '"<caster.damage>*0.05"': "0.5",
        '"<caster.damage>*0.2"': "1",
        '"<caster.damage>*0.5"': "2.5",
        '"<caster.damage>*0.8"': "4",
        "<caster.var.Lifetime>": "60",
        '"<caster.var.Lifetime>-28"': "32",
        '"60-28"': "32",
        # Cooldowns y duraciones matemáticas en SkillsFile_CubossFrosty.yml
        '"(((90)+3)/20)+3"': "7.65",
        '"(((110)+3)/20)+5"': "10.65",
        '"(((40)+3)/20)+3"': "5.15",
        '"((75+3)/20)+5"': "8.9",
        '"((50+3)/20)+10"': "12.65",
        "d=(50+3)+10": "d=63",
        "d=(110+3)+10": "d=123",
        "d=(40+3)+20": "d=63",
        "d=(75+3)+90": "d=168",
        "d=(50+3)+90": "d=143",
        'yaw="<caster.l.yaw>+207"': "yaw=0",
        'pitch="<caster.l.pitch>"': "pitch=0",
        '"1.0"': "1.0",
        '"0.0"': "0.0",
        '"1"': "1",
        '"0"': "0",
    }
    for k, v in expr_map.items():
        txt = txt.replace(k, v)

    # 3. BossBar nativa en Cuboss-Frosty y limpieza de barCreate/barSet rotos en MythicMobs Free
    txt = txt.replace('value="(((<caster.hp>/<caster.mhp>)*100)/100)";', "value=1.0;")

    if is_boss_mob:
        bossbar_block = (
            "  Display: '&b Frosty Cuboss'\n"
            "  BossBar:\n"
            "    Enabled: true\n"
            "    Title: '&b&l❄ Frosty Cuboss'\n"
            "    Range: 45\n"
            "    Color: BLUE\n"
            "    Style: SOLID"
        )
        txt = txt.replace("  Display: '&b Frosty Cuboss'", bossbar_block, 1)
        txt = re.sub(
            r"  - barSet\{\s*name=\"Health\";[\s\S]*?\} @self ~onTimer:1 \?!hasaura\{aura=Damaged\}\n",
            "",
            txt,
        )
        txt = txt.replace("  - skill{s=Cuboss-Frosty-DeathFlickering;repeat=100;repeatInterval=1} @self ~onDeath\n", "")

    if "SkillsFile_CubossFrosty.yml" in fname:
        txt = re.sub(r"  - barCreate\{[\s\S]*?\} @self\n", "", txt)
        txt = re.sub(r"  - barSet\{[\s\S]*?\} @self\n", "", txt)
        txt = txt.replace("  - skill{s=Cuboss-Frosty-DeathBossbarFlicker;repeat=100;repeatInterval=1}\n", "")
        # Simplificar Cuboss-ForceLookTarget (usa atan2/sqrt Premium) a look{force=true}
        if "Cuboss-ForceLookTarget:" in txt:
            idx = txt.index("Cuboss-ForceLookTarget:")
            txt = (
                txt[:idx]
                + "Cuboss-ForceLookTarget:\n"
                + "  CancelIfNoTargets: true\n"
                + "  Conditions:\n"
                + "  - targets{a=>0}\n"
                + "  Skills:\n"
                + "  - look{force=true} @Target\n"
            )

    return txt


def main() -> None:
    if os.path.exists(OUT_PACKS):
        shutil.rmtree(OUT_PACKS)
    shutil.copytree(SRC_PACKS, OUT_PACKS)

    for path in glob.glob(os.path.join(OUT_PACKS, "**", "*.yml"), recursive=True):
        with open(path, "r", encoding="utf-8", errors="ignore") as f:
            orig = f.read()
        fixed = fix_yaml_content(orig, path)
        with open(path, "w", encoding="utf-8") as f:
            f.write(fixed)

    print("Pack CubossFrosty adaptado a MythicMobs Free + Paper 1.21.11 en:", OUT_PACKS)


if __name__ == "__main__":
    main()
