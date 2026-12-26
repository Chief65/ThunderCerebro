import json
import os

base = r"C:\Users\PC\Desktop\ThunderCerebro\creator\lab\ThunderTutorial"
with open(os.path.join(base, "assets", "voice_durations.json"), encoding="utf-8") as f:
    durs = json.load(f)

lines = [
    "dialogue:",
    "  chars-per-tick: 1",
    '  name-prefix: "&#FEEB00&lValyr &8» &f"',
    "",
    "sprites:",
    "  enabled: true",
    '  normal: "\\uE201"',
    '  sarcastic: "\\uE202"',
    '  scared: "\\uE203"',
    '  epic: "\\uE204"',
    "",
    "cinematic:",
    "  auto-start-on-first-join: true",
    "  skip-unlock-ticks: 100",
    "",
    "crypt:",
    "  required-kills: 3",
    "  spawn-count: 3",
    "  prevent-death: true",
    "",
    "voices:",
    "  holds:",
]
for k, v in durs.items():
    visible_len = len("Valyr » " + v["text"])
    hold = max(20, v["ticks"] - visible_len + 6)
    lines.append(f"    {k}: {hold}")

lines += [
    "",
    "locations:",
    "  cinematic:",
    "    plano1:",
    '      world: "world"',
    "      duration-ticks: 220",
    "      start: { x: 0.0, y: 80.0, z: 0.0, yaw: 0.0, pitch: 5.0 }",
    "      end:   { x: 0.0, y: 80.0, z: 12.0, yaw: 0.0, pitch: 10.0 }",
    "    plano2:",
    '      world: "world"',
    "      duration-ticks: 260",
    "      start: { x: 30.0, y: 72.0, z: 0.0, yaw: 0.0, pitch: 15.0 }",
    "      end:   { x: 30.0, y: 78.0, z: 8.0, yaw: 0.0, pitch: -5.0 }",
    "    plano3:",
    '      world: "world"',
    "      duration-ticks: 360",
    "      start: { x: 60.0, y: 74.0, z: 0.0, yaw: 0.0, pitch: 0.0 }",
    "      end:   { x: 60.0, y: 74.0, z: 6.0, yaw: 0.0, pitch: 5.0 }",
    "  crypt:",
    '    spawn: { world: "world", x: 60.0, y: 72.0, z: 6.0, yaw: 0.0, pitch: 0.0 }',
    '    mob-spawn: { world: "world", x: 66.0, y: 72.0, z: 12.0, yaw: 0.0, pitch: 0.0 }',
    "  refuge:",
    '    spawn: { world: "world", x: 100.0, y: 72.0, z: 100.0, yaw: 0.0, pitch: 0.0 }',
    '    forge: { world: "world", x: 112.0, y: 72.0, z: 100.0, yaw: 0.0, pitch: 0.0 }',
    '    portal: { world: "world", x: 125.0, y: 72.0, z: 100.0, yaw: 0.0, pitch: 0.0 }',
]

out = os.path.join(base, "src", "main", "resources", "config.yml")
with open(out, "w", encoding="utf-8") as f:
    f.write("\n".join(lines) + "\n")
print("config.yml generado con holds calibrados.")
