import os
import json
import time
import urllib.request

script_dir = os.path.dirname(os.path.abspath(__file__))
env_path = os.path.join(script_dir, ".env")

token = None
with open(env_path, "r", encoding="utf-8") as f:
    for line in f:
        if line.startswith("DISCORD_BOT_TOKEN="):
            token = line.split("=", 1)[1].strip()

guild_id = "1374642286029176923"
channel_id = "1567986286831214624"  # 🏡・𝖨nformacion
app_id = "1552716487100342404"
user_agent = "DiscordBot (https://thundermc.es, 2.0.0)"
COLOR_FEEB00 = 16762880

def discord_api(method, endpoint, body=None):
    url = f"https://discord.com/api/v10{endpoint}"
    headers = {
        "Authorization": f"Bot {token}",
        "User-Agent": user_agent,
    }
    data = None
    if body is not None:
        headers["Content-Type"] = "application/json; charset=utf-8"
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req) as resp:
            raw = resp.read().decode("utf-8")
            return json.loads(raw) if raw else {}
    except urllib.error.HTTPError as e:
        err = e.read().decode("utf-8", errors="replace")
        print(f"HTTP ERROR {e.code} on {method} {endpoint}: {err}")
        raise

def discord_api_multipart(endpoint, body, file_path, file_name, mime_type="image/gif"):
    url = f"https://discord.com/api/v10{endpoint}"
    boundary = "----ThunderBoundary7MA4YWxkTrZu0gW"
    parts = []
    parts.append(
        f"--{boundary}\r\n".encode("utf-8")
        + b'Content-Disposition: form-data; name="payload_json"\r\n'
        + b'Content-Type: application/json; charset=utf-8\r\n\r\n'
        + json.dumps(body, ensure_ascii=False).encode("utf-8")
        + b"\r\n"
    )
    with open(file_path, "rb") as bf:
        file_bytes = bf.read()
    parts.append(
        f"--{boundary}\r\n".encode("utf-8")
        + f'Content-Disposition: form-data; name="files[0]"; filename="{file_name}"\r\n'.encode("utf-8")
        + f"Content-Type: {mime_type}\r\n\r\n".encode("utf-8")
        + file_bytes
        + f"\r\n--{boundary}--\r\n".encode("utf-8")
    )
    body_data = b"".join(parts)
    headers = {
        "Authorization": f"Bot {token}",
        "User-Agent": user_agent,
        "Content-Type": f"multipart/form-data; boundary={boundary}",
    }
    req = urllib.request.Request(url, data=body_data, headers=headers, method="POST")
    try:
        with urllib.request.urlopen(req) as resp:
            raw = resp.read().decode("utf-8")
            return json.loads(raw) if raw else {}
    except urllib.error.HTTPError as e:
        err = e.read().decode("utf-8", errors="replace")
        print(f"HTTP ERROR {e.code} on POST multipart {endpoint}: {err}")
        raise

print("1. Limpiando mensajes previos en el canal oficial 1567986286831214624 si hubiera...")
old_msgs = discord_api("GET", f"/channels/{channel_id}/messages?limit=10")
for m in old_msgs:
    try:
        discord_api("DELETE", f"/channels/{channel_id}/messages/{m['id']}")
        print(f"   Mensaje previo eliminado: {m['id']}")
        time.sleep(0.3)
    except Exception as e:
        print(f"   Aviso al borrar mensaje previo: {e}")

print("2. Creando los hilos en el canal 🏡・𝖨nformacion...")
threads_to_create = [
    ("jugar",         "🕹️・empezar-a-jugar"),
    ("verificacion",  "🤖・verificacion-minecraft"),
    ("voicechat",     "🎙️・chat-de-voz"),
    ("reglas",        "📜・normativa-y-reglas"),
    ("postulaciones", "🔎・postulaciones"),
    ("tickets",       "🎫・soporte-y-tickets"),
]

thread_ids = {}
for key, name in threads_to_create:
    res = discord_api("POST", f"/channels/{channel_id}/threads", {
        "name": name,
        "auto_archive_duration": 10080,
        "type": 11
    })
    tid = res["id"]
    thread_ids[key] = tid
    print(f"   Hilo creado: {name} -> {tid}")
    # Borrar mensaje de creación de hilo en el canal principal
    try:
        discord_api("DELETE", f"/channels/{channel_id}/messages/{tid}")
    except Exception:
        pass
    time.sleep(0.35)

url_jugar         = f"https://discord.com/channels/{guild_id}/{thread_ids['jugar']}"
url_verif         = f"https://discord.com/channels/{guild_id}/{thread_ids['verificacion']}"
url_voicechat     = f"https://discord.com/channels/{guild_id}/{thread_ids['voicechat']}"
url_reglas        = f"https://discord.com/channels/{guild_id}/{thread_ids['reglas']}"
url_postulaciones = f"https://discord.com/channels/{guild_id}/{thread_ids['postulaciones']}"
url_tienda        = "https://tienda.thundermc.es/"
url_tickets       = f"https://discord.com/channels/{guild_id}/1374644365758169178"

# Emojis IDs
# Logo Thunder 10 fragmentos
logo_10_top = (
    "<:th52_1:1568184263633805392>"
    "<:th52_2:1568184265739604088>"
    "<:th52_3:1568184268025241611>"
    "<:th52_4:1568184270152015893>"
    "<:th52_5:1568184272651550780>"
)
logo_10_bot = (
    "<:th52_6:1568184274748837928>"
    "<:th52_7:1568184276766429234>"
    "<:th52_8:1568184278720970815>"
    "<:th52_9:1568184281203871754>"
    "<:th52_10:1568184283087241218>"
)

# Iconos 2x2
j_top = "<:qo_jugar_tl:1568267685660463234><:qo_jugar_tr:1568267692467818498>"
j_bot = "<:qo_jugar_bl:1568267699316986006><:qo_jugar_br:1568267705939660910>"

mc_top = "<:qo_mc_tl:1569341595394900088><:qo_mc_tr:1569341597819207680>"
mc_bot = "<:qo_mc_bl:1569341600297918495><:qo_mc_br:1569341602848313434>"

v_top = "<:qo_voz_tl:1568237980756213765><:qo_voz_tr:1568237988394176552>"
v_bot = "<:qo_voz_bl:1568237997672108052><:qo_voz_br:1568238004483399792>"

r_top = "<:qo_reglas_tl:1568238011794067466><:qo_reglas_tr:1568238018995949720>"
r_bot = "<:qo_reglas_bl:1568238026222731366><:qo_reglas_br:1568238033013047511>"

p_top = "<:qo_post_tl:1568238040021991437><:qo_post_tr:1568238047730995241>"
p_bot = "<:qo_post_bl:1568238054865637556><:qo_post_br:1568238061555556375>"

t_top = "<:qo_tienda_tl:1568238068941590600><:qo_tienda_tr:1568238077757882571>"
t_bot = "<:qo_tienda_bl:1568238085337120880><:qo_tienda_br:1568238093155180655>"

s_top = "<:qo_soporte_tl:1568238102051422288><:qo_soporte_tr:1568238110070808636>"
s_bot = "<:qo_soporte_bl:1568238119801720912><:qo_soporte_br:1568238128391786577>"

def make_section(content_text, url):
    return {
        "type": 9,
        "components": [
            {
                "type": 10,
                "content": content_text
            }
        ],
        "accessory": {
            "type": 2,
            "style": 5,
            "emoji": {
                "id": "1568181296654590023",
                "name": "th_ir_w"
            },
            "url": url
        }
    }

gif_name = "cartel_thundermc_short.gif"
container_components = [
    {
        "type": 12,
        "items": [
            {
                "media": {
                    "url": f"attachment://{gif_name}"
                }
            }
        ]
    },
    {
        "type": 10,
        "content": (
            "## <:th_cartel_w:1568175356861743235> ThunderMC | ¡Juega a lo Grande! ⸻\n"
            "-# Todo lo que necesitas tener a tu alcance aquí:"
        )
    },
    make_section(f"{j_top} **¿Cómo jugar?**\n{j_bot} Entra a jugar rápidamente.", url_jugar),
    make_section(f"{mc_top} **Verificación Minecraft**\n{mc_bot} Conecta tu cuenta de Discord con Minecraft.", url_verif),
    make_section(f"{v_top} **Chat de Voz**\n{v_bot} Comunícate por proximidad.", url_voicechat),
    make_section(f"{r_top} **Normativa Oficial**\n{r_bot} Conoce el reglamento.", url_reglas),
    make_section(f"{p_top} **Postulaciones**\n{p_bot} Postúlate para entrar a nuestro equipo", url_postulaciones),
    make_section(f"{t_top} **Tienda Oficial**\n{t_bot} Visita nuestra tienda web.", url_tienda),
    make_section(f"{s_top} **Soporte Flash**\n{s_bot} Abre un ticket para recibir soporte", url_tickets),
    {"type": 14, "divider": False, "spacing": 1},
    {"type": 14, "divider": True, "spacing": 2},
    {
        "type": 10,
        "content": (
            f"{logo_10_top}⠀ **Links Interesantes:**\n"
            f"{logo_10_bot}⠀ [Tienda](https://tienda.thundermc.es/) • [Tiktok](https://www.tiktok.com/@somosthundermc_?lang=es) • [YouTube](https://www.youtube.com/@somosthundermc/featured)"
        )
    }
]

main_payload = {
    "flags": 32768,
    "allowed_mentions": {"parse": []},
    "components": [
        {
            "type": 17,
            "components": container_components
        }
    ]
}

print("3. Enviando mensaje principal Components v2 con el GIF a 🏡・𝖨nformacion...")
gif_path = r"C:\Users\PC\Desktop\ThunderCerebro\creator\output\renders\cartel_thundermc_short.gif"
res_main = discord_api_multipart(f"/channels/{channel_id}/messages", main_payload, gif_path, gif_name, "image/gif")
main_msg_id = res_main["id"]
back_url = f"https://discord.com/channels/{guild_id}/{channel_id}/{main_msg_id}"
print(f"   SUCCESS: Mensaje principal publicado (ID: {main_msg_id})")
print(f"   URL de retorno generada: {back_url}")

print("4. Poblando los 6 hilos con sus respectivos contenidos oficiales...")

# Hilo 1: Jugar
discord_api("POST", f"/channels/{thread_ids['jugar']}/messages", {
    "flags": 32768,
    "allowed_mentions": {"parse": []},
    "components": [
        {
            "type": 17,
            "components": [
                {
                    "type": 9,
                    "components": [
                        {
                            "type": 10,
                            "content": (
                                "### 👋 ¡Bienvenid@ a ThunderMC!\n"
                                "¡Estamos muy felices de que estés aquí!\n"
                                "-# ᴇᴍᴘɪᴇᴢᴀ ᴛᴜ ᴀᴠᴇɴᴛᴜʀᴀ ᴜɴɪᴇɴᴅᴏᴛᴇ ᴀʟ ꜱᴇʀᴠɪᴅᴏʀ\n\n"
                                "**Encontraras:**\n"
                                "`🏰` Dungeons Unicas\n"
                                "`🐉` Jefes Custom\n"
                                "`🔮` Objetos Magicos\n"
                                "`🎍` Y mucho más"
                            )
                        }
                    ],
                    "accessory": {
                        "type": 11,
                        "media": {
                            "url": "https://cdn.discordapp.com/attachments/1552723526996336724/1560474539547299901/minecraft_compass_transparent.png?ex=6aee882a&is=6aed36aa&hm=26bfe9a9a2dd5bdde582e426e6958b6fb095e524ad1fe597e06460f7ae1b8bd1&"
                        }
                    }
                },
                {
                    "type": 10,
                    "content": (
                        "↓ IP del Servidor (Version 1.21.1+  ) ↓\n"
                        "```text\nthundermc.es\n```\n"
                        "-# 📱 Puerto Bedrock: `19132` | 🎮 Java: Puerto por defecto\n\n"
                        "**Links Interesantes:**\n"
                        "-# [Tienda](https://tienda.thundermc.es/) • [Tiktok](https://www.tiktok.com/@somosthundermc_?lang=es) • [YouTube](https://www.youtube.com/@somosthundermc/featured)"
                    )
                }
            ]
        },
        {
            "type": 1,
            "components": [
                {
                    "type": 2,
                    "style": 5,
                    "label": "Volver al Inicio",
                    "emoji": {"name": "⬅️"},
                    "url": back_url
                }
            ]
        }
    ]
})
print("   [1/6] Hilo 'empezar-a-jugar' poblado.")
time.sleep(0.3)

# Hilo 2: Verificación Minecraft (Bajo Construcción)
discord_api("POST", f"/channels/{thread_ids['verificacion']}/messages", {
    "embeds": [
        {
            "title": "🚧 Verificación Minecraft | En Construcción",
            "description": (
                "### 🔨 Módulo de Sincronización en Desarrollo\n"
                "Estamos implementando el sistema automatizado de vinculación entre cuentas de **Minecraft** y **Discord**.\n\n"
                "-# ᴇꜱᴛᴀᴍᴏꜱ ᴛʀᴀʙᴀᴊᴀɴᴅᴏ ᴘᴀʀᴀ ᴏꜰʀᴇᴄᴇʀᴛᴇ ʟᴀ ᴍᴇᴊᴏʀ ᴇxᴘᴇʀɪᴇɴᴄɪᴀ\n\n"
                "`🔗` **¿Qué incluirá este apartado?**\n"
                "> **Sincronización de Rangos:** Tus compras y rangos VIP se reflejarán al instante en Discord.\n"
                "> **Recompensas Exclusivas:** Recompensas y cosméticos in-game por vincular tu cuenta.\n"
                "> **Seguridad Reforzada:** Protección de identidad e historial de sanciones unificado.\n\n"
                "`📢` **Estado del Módulo:**\n"
                "> El comando y flujo de verificación estarán disponibles próximamente. Notificaremos su apertura oficial por anuncios de la network."
            ),
            "color": COLOR_FEEB00,
            "footer": {
                "text": "ThunderMC Network • Sistema de Verificación Oficial"
            }
        }
    ],
    "components": [
        {
            "type": 1,
            "components": [
                {
                    "type": 2,
                    "style": 5,
                    "label": "Volver al Inicio",
                    "emoji": {"name": "⬅️"},
                    "url": back_url
                }
            ]
        }
    ]
})
print("   [2/6] Hilo 'verificacion-minecraft' poblado.")
time.sleep(0.3)

# Hilo 3: Chat de Voz
discord_api("POST", f"/channels/{thread_ids['voicechat']}/messages", {
    "flags": 32768,
    "allowed_mentions": {"parse": []},
    "components": [
        {
            "type": 17,
            "components": [
                {
                    "type": 9,
                    "components": [
                        {
                            "type": 10,
                            "content": (
                                "### 🎙️ Chat de Voz por Proximidad\n"
                                "¡Habla y escucha a los jugadores cercanos dentro del juego!\n"
                                "-# ᴄᴏᴍᴜɴɪ́ᴄᴀᴛᴇ ᴇɴ ᴛɪᴇᴍᴘᴏ ʀᴇᴀʟ ᴄᴏɴ ʟᴀ ᴄᴏᴍᴜɴɪᴅᴀᴅ\n\n"
                                "**Instalación (Solo Java):**\n"
                                "`1️⃣` Descarga **Simple Voice Chat** (Versión 1.21+) para Fabric o Forge.\n"
                                "`2️⃣` Arrastra el mod a tu carpeta `.minecraft/mods`.\n"
                                "`3️⃣` Entra al servidor y presiona la tecla `V` para configurar tu micrófono."
                            )
                        }
                    ],
                    "accessory": {
                        "type": 11,
                        "media": {
                            "url": "https://discord-webhook.com/uploads/41b520d24d1e2e07d03a472e445a83ef.png"
                        }
                    }
                },
                {
                    "type": 10,
                    "content": (
                        "**Compatibilidad:**\n"
                        "`💻` **Java:** Compatible con voz por proximidad y canales de grupo.\n"
                        "`📱` **Bedrock:** El mod no está disponible para Bedrock. ¡Únete a los **canales de voz de Discord** para hablar mientras juegas!\n\n"
                        "> Ver tutorial recomendado: [¡Click Aquí!](https://www.youtube.com/watch?v=nEVSaJjMPKs)\n\n"
                        "↓ IP del Servidor (Version 1.21.1+  ) ↓\n"
                        "```text\nthundermc.es\n```\n"
                        "-# 📱 Puerto Bedrock: `19132` | 🎮 Java: Puerto por defecto\n\n"
                        "-# [Tienda](https://tienda.thundermc.es/) • [Tiktok](https://www.tiktok.com/@somosthundermc_?lang=es) • [YouTube](https://www.youtube.com/@somosthundermc/featured)"
                    )
                }
            ]
        },
        {
            "type": 1,
            "components": [
                {
                    "type": 2,
                    "style": 5,
                    "label": "Volver al Inicio",
                    "emoji": {"name": "⬅️"},
                    "url": back_url
                },
                {
                    "type": 2,
                    "style": 5,
                    "label": "Descargar Simple Voice Chat (Modrinth)",
                    "emoji": {"name": "📥"},
                    "url": "https://modrinth.com/mod/simple-voice-chat"
                }
            ]
        }
    ]
})
print("   [3/6] Hilo 'chat-de-voz' poblado.")
time.sleep(0.3)

# Hilo 4: Normativa Oficial
with open(r"C:\Users\PC\Desktop\ThunderCerebro\creator\output\discord\menu_normativa_v2.json", "r", encoding="utf-8") as f:
    normativa_payload = json.load(f)

# Actualizar el botón de retorno y ticket al servidor oficial
for comp in normativa_payload.get("components", []):
    for sub in comp.get("components", []):
        if sub.get("label") == "Volver al Inicio":
            sub["url"] = back_url
        elif "Ticket" in (sub.get("label") or ""):
            sub["url"] = url_tickets

discord_api("POST", f"/channels/{thread_ids['reglas']}/messages", normativa_payload)
print("   [4/6] Hilo 'normativa-y-reglas' poblado.")
time.sleep(0.3)

# Hilo 5: Postulaciones (Bajo Construcción)
discord_api("POST", f"/channels/{thread_ids['postulaciones']}/messages", {
    "embeds": [
        {
            "title": "🚧 Convocatorias & Postulaciones | En Construcción",
            "description": (
                "### 🔨 Convocatorias Temporalmente Cerradas\n"
                "El sistema de solicitudes y formularios oficiales para formar parte del equipo de **ThunderMC** se encuentra actualmente en **reestructuración y mantenimiento interno**.\n\n"
                "-# ᴘʀᴏ́xɪᴍᴀᴍᴇɴᴛᴇ ɴᴜᴇᴠᴀꜱ ᴄᴏɴᴠᴏᴄᴀᴛᴏʀɪᴀꜱ ᴏꜰɪᴄɪᴀʟᴇꜱ\n\n"
                "`📋` **Estado de las Áreas:**\n"
                "> `🛡️` **Staff / Moderación:** Cerrado temporalmente por actualización de protocolos de moderación.\n"
                "> `🎥` **Media / Creadores:** Cerrado temporalmente por renovación del programa de creadores.\n"
                "> `🛠️` **Contribuidor Oficial:** Cerrado temporalmente por revisión técnica y de proyectos.\n\n"
                "`📢` **Próxima Reapertura:**\n"
                "> Anunciaremos la apertura de nuevas convocatorias a través de los canales informativos de Discord. ¡Estate atento a los anuncios oficiales!"
            ),
            "color": COLOR_FEEB00,
            "footer": {
                "text": "ThunderMC Network • Departamento de Recursos y Equipo"
            }
        }
    ],
    "components": [
        {
            "type": 1,
            "components": [
                {
                    "type": 2,
                    "style": 5,
                    "label": "Volver al Inicio",
                    "emoji": {"name": "⬅️"},
                    "url": back_url
                },
                {
                    "type": 2,
                    "style": 5,
                    "label": "Dudas o Soporte (Tickets)",
                    "emoji": {"name": "🎫"},
                    "url": url_tickets
                }
            ]
        }
    ]
})
print("   [5/6] Hilo 'postulaciones' poblado.")
time.sleep(0.3)

# Hilo 6: Soporte y Tickets
discord_api("POST", f"/channels/{thread_ids['tickets']}/messages", {
    "embeds": [
        {
            "title": "🎫 Soporte Flash V.1 | ThunderMC",
            "description": (
                "¿Necesitas asistencia técnica, reportar a un jugador o ayuda con una compra de la tienda?\n"
                "-# ᴀᴛᴇɴᴄɪᴏɴ ᴏꜰɪᴄɪᴀʟ ʏ ʀᴇꜱᴏʟᴜᴄɪᴏɴ ᴅᴇ ɪɴᴄɪᴅᴇɴᴄɪᴀꜱ\n\n"
                "**¿Cómo funciona nuestro soporte?**\n"
                "`1️⃣` Dirígete al canal de soporte o pulsa el botón de apertura de ticket.\n"
                "`2️⃣` Describe tu caso adjuntando pruebas (capturas o vídeo si es un reporte).\n"
                "`3️⃣` Un miembro del Staff te atenderá de forma privada a la mayor brevedad.\n\n"
                "> ⚠️ Por favor, evita abrir múltiples tickets por el mismo motivo."
            ),
            "color": COLOR_FEEB00
        }
    ],
    "components": [
        {
            "type": 1,
            "components": [
                {
                    "type": 2,
                    "style": 5,
                    "label": "Volver al Inicio",
                    "emoji": {"name": "⬅️"},
                    "url": back_url
                },
                {
                    "type": 2,
                    "style": 5,
                    "label": "Abrir Ticket de Soporte",
                    "emoji": {"name": "📬"},
                    "url": url_tickets
                }
            ]
        }
    ]
})
print("   [6/6] Hilo 'soporte-y-tickets' poblado.")

print("\n🚀 DESPLIEGUE COMPLETO EN EL DISCORD OFICIAL CON ÉXITO.")
