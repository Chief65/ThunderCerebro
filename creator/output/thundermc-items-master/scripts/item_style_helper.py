"""
Utilidades de estilo ThunderMC para ítems custom (1.21.11):
- Conversión a Small Caps Unicode
- Generación de gradientes HEX (formato ExecutableItems &#RRGGBB y JSON 1.21.11)
- Generación exacta de las 6 calidades oficiales (SUPER, RARA, EPICA, MITICA, DIVINA, LIMITED)
"""

from typing import Dict, List, Tuple

SMALL_CAPS_MAP = str.maketrans(
    "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ",
    "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ",
)

QUALITIES: Dict[str, Dict] = {
    "SUPER": {
        "letters": [("S", "#4BFD00"), ("U", "#47F504"), ("P", "#44EC08"), ("E", "#40E40C"), ("R", "#3CDB10")],
        "stars_on": 1,
        "last_hex": "#3CDB10",
    },
    "RARA": {
        "letters": [("R", "#008DFF"), ("A", "#0AA1FF"), ("R", "#13B4FF"), ("A", "#1DC8FF")],
        "stars_on": 2,
        "last_hex": "#1DC8FF",
    },
    "EPICA": {
        "letters": [("E", "#A84EDE"), ("P", "#9B45DF"), ("I", "#8E3CE0"), ("C", "#8033E1"), ("A", "#732AE2")],
        "stars_on": 3,
        "last_hex": "#732AE2",
    },
    "MITICA": {
        "letters": [("M", "#B01111"), ("I", "#B61515"), ("T", "#BD1919"), ("I", "#C31E1E"), ("C", "#CA2222"), ("A", "#D02626")],
        "stars_on": 4,
        "last_hex": "#D02626",
    },
    "DIVINA": {
        "letters": [("D", "#FD9A00"), ("I", "#FAAE00"), ("V", "#F7C200"), ("I", "#F5D700"), ("N", "#F2EB00"), ("A", "#EFFF00")],
        "stars_on": 5,
        "last_hex": "#EFFF00",
    },
    "LIMITED": {
        "letters": [
            ("¡", "#FF4B4B"), ("L", "#FF8B2D"), ("I", "#FFD031"), ("M", "#DCFF39"),
            ("I", "#A5FF3F"), ("T", "#6DFF45"), ("E", "#3BFFC7"), ("D", "#58D0FF"), ("!", "#5489FF"),
        ],
        "stars_hex": ["#FD9A00", "#FAB300", "#F6CD00", "#F3E600", "#EFFF00"],
        "last_hex": "#5489FF",
    },
}


def to_small_caps(text: str) -> str:
    return text.translate(SMALL_CAPS_MAP)


def hex_to_rgb(hex_color: str) -> Tuple[int, int, int]:
    h = hex_color.lstrip("#")
    return int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16)


def interpolate_gradient(text: str, start_hex: str, end_hex: str) -> List[Tuple[str, str]]:
    r1, g1, b1 = hex_to_rgb(start_hex)
    r2, g2, b2 = hex_to_rgb(end_hex)
    chars = list(text)
    n = max(len(chars) - 1, 1)
    result = []
    for i, ch in enumerate(chars):
        t = i / n
        r = round(r1 + (r2 - r1) * t)
        g = round(g1 + (g2 - g1) * t)
        b = round(b1 + (b2 - b1) * t)
        result.append((ch, f"#{r:02X}{g:02X}{b:02X}"))
    return result


def gradient_legacy(text: str, start_hex: str, end_hex: str, bold: bool = True) -> str:
    pairs = interpolate_gradient(text, start_hex, end_hex)
    b_tag = "&l" if bold else ""
    out = []
    for ch, hx in pairs:
        if ch == " ":
            out.append(" ")
        else:
            out.append(f"&{hx}{b_tag}{ch}")
    return "".join(out)


def quality_line_legacy(quality: str) -> str:
    q = QUALITIES[quality.upper()]
    letters = "".join(f"&{hx}&l{ch}" for ch, hx in q["letters"])
    if quality.upper() == "LIMITED":
        stars = "".join(f"&{hx}&m⭐" for hx in q["stars_hex"])
        return f" &8⁂ {letters} {stars}"
    on = "⭐" * q["stars_on"]
    off = "⭐" * (5 - q["stars_on"])
    stars = f"&e{on}" + (f"&7{off}" if off else "")
    return f" &8⁂ {letters} {stars}"


def quality_line_component(quality: str) -> dict:
    q = QUALITIES[quality.upper()]
    extra = [{"text": "⁂ ", "color": "dark_gray", "italic": False}]
    for ch, hx in q["letters"]:
        extra.append({"text": ch, "color": hx, "bold": True, "italic": False})
    if quality.upper() == "LIMITED":
        extra.append({"text": " ", "italic": False})
        for hx in q["stars_hex"]:
            extra.append({"text": "⭐", "color": hx, "strikethrough": True, "italic": False})
    else:
        on = "⭐" * q["stars_on"]
        off = "⭐" * (5 - q["stars_on"])
        extra.append({"text": f" {on}", "color": "yellow", "italic": False})
        if off:
            extra.append({"text": off, "color": "gray", "italic": False})
    return {"text": " ", "italic": False, "extra": extra}


if __name__ == "__main__":
    print("Small Caps:", to_small_caps("set halloween 2026"))
    print("Gradiente:", gradient_legacy("Espada Oscura", "#FF6A00", "#FF8C00"))
    for name in QUALITIES:
        print(name, "->", quality_line_legacy(name))
