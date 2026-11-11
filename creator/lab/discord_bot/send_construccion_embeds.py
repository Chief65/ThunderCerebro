import os
import json
import urllib.request
import time

script_dir = os.path.dirname(os.path.abspath(__file__))
env_path = os.path.join(script_dir, ".env")

token = None
with open(env_path, "r", encoding="utf-8") as f:
    for line in f:
        if line.startswith("DISCORD_BOT_TOKEN="):
            token = line.split("=", 1)[1].strip()

user_agent = "DiscordBot (https://thundermc.es, 2.0.0)"
COLOR_THUNDER = 16762880  # #FFC800 (Amarillo dorado corporativo)
URL_INICIO = "https://discord.com/channels/1552715004669726802/1552723526996336724/1568202169633603704"
URL_TICKETS = "https://discord.com/channels/1552715004669726802/1374644365758169178"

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
    with urllib.request.urlopen(req) as resp:
        raw = resp.read().decode("utf-8")
        return json.loads(raw) if raw else {}

def clear_channel(cid):
    print(f"Comprobando mensajes en canal {cid}...")
    msgs = discord_api("GET", f"/channels/{cid}/messages?limit=20")
    for m in msgs:
        try:
            discord_api("DELETE", f"/channels/{cid}/messages/{m['id']}")
            print(f"  [BORRADO] Mensaje {m['id']} en {cid}")
            time.sleep(0.3)
        except Exception as e:
            print(f"  [ERROR BORRADO] {m['id']}: {e}")

# 1. Payload Verificación Minecraft
payload_verificacion = {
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
            "color": COLOR_THUNDER,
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
                    "url": URL_INICIO
                }
            ]
        }
    ]
}

# 2. Payload Postulaciones
payload_postulaciones = {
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
            "color": COLOR_THUNDER,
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
                    "url": URL_INICIO
                },
                {
                    "type": 2,
                    "style": 5,
                    "label": "Dudas o Soporte (Tickets)",
                    "emoji": {"name": "🎫"},
                    "url": URL_TICKETS
                }
            ]
        }
    ]
}

channel_verificacion = "1568311086321631273"
thread_postulaciones = "1568202156090073101"

print("--- 1. PROCESANDO POSTULACIONES ---")
clear_channel(thread_postulaciones)
res_post = discord_api("POST", f"/channels/{thread_postulaciones}/messages", payload_postulaciones)
print(f"  [ENVIADO] Embed 'Bajo Construcción' enviado a Postulaciones ({thread_postulaciones}) -> Msg ID: {res_post['id']}")

print("\n--- 2. PROCESANDO VERIFICACIÓN MINECRAFT ---")
clear_channel(channel_verificacion)
res_verif = discord_api("POST", f"/channels/{channel_verificacion}/messages", payload_verificacion)
print(f"  [ENVIADO] Embed 'Bajo Construcción' enviado a Verificación Minecraft ({channel_verificacion}) -> Msg ID: {res_verif['id']}")

# Guardar los archivos de salida en creator/output/discord/
output_dir = r"C:\Users\PC\Desktop\ThunderCerebro\creator\output\discord"
with open(os.path.join(output_dir, "verificacion_construccion_embed.json"), "w", encoding="utf-8") as f:
    json.dump(payload_verificacion, f, ensure_ascii=False, indent=2)

with open(os.path.join(output_dir, "postulaciones_construccion_embed.json"), "w", encoding="utf-8") as f:
    json.dump(payload_postulaciones, f, ensure_ascii=False, indent=2)

print("\nArchivos JSON guardados en creator/output/discord/ correctamente.")
