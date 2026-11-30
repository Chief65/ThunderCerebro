"""
ThunderLink — Módulo de vinculación Minecraft ↔ Discord para Fabio (gateway_bot.py).

Se integra con la base de datos MySQL compartida (s114753_discordlink) usando
mysql-connector-python en hilos de trabajo (asyncio.to_thread) para no bloquear
el bucle principal del Gateway.
"""

from __future__ import annotations

import asyncio
import time
from typing import Any, Callable, Optional

try:
    import mysql.connector
    from mysql.connector import pooling
    MYSQL_AVAILABLE = True
except ImportError:
    mysql = None  # type: ignore
    pooling = None  # type: ignore
    MYSQL_AVAILABLE = False

DISCORD_EPOCH_MS = 1420070400000
THUNDER_YELLOW = 0xFEEB00
COLOR_SUCCESS = 0x2ECC71
COLOR_ERROR = 0xE74C3C
MAX_OTP_ATTEMPTS = 3


def snowflake_age_days(user_id: str) -> float:
    """Calcula la antigüedad en días de una cuenta de Discord desde su Snowflake ID."""
    created_ms = (int(user_id) >> 22) + DISCORD_EPOCH_MS
    return max(0.0, (time.time() - (created_ms / 1000.0)) / 86400.0)


class ThunderLinkStore:
    """Acceso síncrono a MySQL encapsulado para ejecutarse vía asyncio.to_thread."""

    def __init__(
        self,
        host: str,
        port: int,
        database: str,
        user: str,
        password: str,
        pool_size: int = 4,
    ) -> None:
        self._pool = pooling.MySQLConnectionPool(
            pool_name="thunderlink_fabio_pool",
            pool_size=pool_size,
            host=host,
            port=port,
            database=database,
            user=user,
            password=password,
            charset="utf8mb4",
            autocommit=False,
        )

    def _conn(self):
        return self._pool.get_connection()

    def get_link_by_discord(self, discord_id: str) -> Optional[dict[str, Any]]:
        conn = self._conn()
        try:
            cur = conn.cursor(dictionary=True)
            cur.execute(
                "SELECT mc_uuid, mc_name, is_bedrock, linked_at FROM tl_accounts WHERE discord_id = %s LIMIT 1",
                (discord_id,),
            )
            return cur.fetchone()
        finally:
            conn.close()

    def verify_and_link(self, code: str, discord_id: str, discord_tag: str) -> tuple[str, dict[str, Any]]:
        """
        Verifica el código OTP y ejecuta la vinculación atómica.
        Devuelve (estado, datos):
          - ("ALREADY_LINKED_DISCORD", {"mc_name": ...})
          - ("CODE_NOT_FOUND", {})
          - ("CODE_EXPIRED", {})
          - ("TOO_MANY_ATTEMPTS", {})
          - ("COOLDOWN_ACTIVE", {"cooldown_until": ...})
          - ("OK", {"mc_uuid": ..., "mc_name": ..., "is_bedrock": ...})
        """
        conn = self._conn()
        try:
            cur = conn.cursor(dictionary=True)

            # 1. Comprobar si este Discord ya tiene una cuenta vinculada
            cur.execute(
                "SELECT mc_uuid, mc_name FROM tl_accounts WHERE discord_id = %s LIMIT 1",
                (discord_id,),
            )
            existing_discord = cur.fetchone()
            if existing_discord:
                return ("ALREADY_LINKED_DISCORD", existing_discord)

            # 2. Buscar código OTP
            cur.execute(
                "SELECT code, mc_uuid, mc_name, is_bedrock, expires_at, attempts, "
                "(expires_at <= NOW()) AS is_expired "
                "FROM tl_codes WHERE code = %s FOR UPDATE",
                (code,),
            )
            row = cur.fetchone()
            if not row:
                return ("CODE_NOT_FOUND", {})

            if row["is_expired"]:
                cur.execute("DELETE FROM tl_codes WHERE code = %s", (code,))
                conn.commit()
                return ("CODE_EXPIRED", {})

            attempts = int(row["attempts"] or 0) + 1
            if attempts > MAX_OTP_ATTEMPTS:
                cur.execute("DELETE FROM tl_codes WHERE code = %s", (code,))
                cur.execute(
                    "INSERT INTO tl_audit_log (mc_uuid, discord_id, action, details) VALUES (%s, %s, 'FAIL_OTP', %s)",
                    (row["mc_uuid"], discord_id, "Max OTP attempts exceeded"),
                )
                conn.commit()
                return ("TOO_MANY_ATTEMPTS", {})

            # Incrementar intentos preventivamente
            cur.execute("UPDATE tl_codes SET attempts = %s WHERE code = %s", (attempts, code))

            # 3. Comprobar cooldown en tl_accounts para ese mc_uuid
            cur.execute(
                "SELECT discord_id, cooldown_until, (cooldown_until IS NOT NULL AND cooldown_until > NOW()) AS in_cooldown "
                "FROM tl_accounts WHERE mc_uuid = %s FOR UPDATE",
                (row["mc_uuid"],),
            )
            acc = cur.fetchone()
            if acc and acc["in_cooldown"]:
                conn.commit()
                return ("COOLDOWN_ACTIVE", {"cooldown_until": str(acc["cooldown_until"])})

            # 4. Vincular cuenta (INSERT ... ON DUPLICATE KEY UPDATE)
            cur.execute(
                """
                INSERT INTO tl_accounts (mc_uuid, mc_name, discord_id, is_bedrock, linked_at, unlinked_at, cooldown_until, link_notified)
                VALUES (%s, %s, %s, %s, NOW(), NULL, NULL, FALSE)
                ON DUPLICATE KEY UPDATE
                    mc_name = VALUES(mc_name),
                    discord_id = VALUES(discord_id),
                    is_bedrock = VALUES(is_bedrock),
                    linked_at = NOW(),
                    unlinked_at = NULL,
                    cooldown_until = NULL,
                    link_notified = FALSE
                """,
                (row["mc_uuid"], row["mc_name"], discord_id, bool(row["is_bedrock"])),
            )

            # 5. Consumir OTP y registrar auditoría
            cur.execute("DELETE FROM tl_codes WHERE code = %s", (code,))
            cur.execute(
                "INSERT INTO tl_audit_log (mc_uuid, discord_id, action, details) VALUES (%s, %s, 'LINK', %s)",
                (row["mc_uuid"], discord_id, f"Linked with Discord {discord_tag}"),
            )
            conn.commit()

            return (
                "OK",
                {
                    "mc_uuid": row["mc_uuid"],
                    "mc_name": row["mc_name"],
                    "is_bedrock": bool(row["is_bedrock"]),
                },
            )
        except Exception:
            conn.rollback()
            raise
        finally:
            conn.close()

    def log_fail_age(self, discord_id: str, age_days: float) -> None:
        conn = self._conn()
        try:
            cur = conn.cursor()
            cur.execute(
                "INSERT INTO tl_audit_log (mc_uuid, discord_id, action, details) VALUES (NULL, %s, 'FAIL_AGE', %s)",
                (discord_id, f"Account age {age_days:.1f}d < minimum"),
            )
            conn.commit()
        finally:
            conn.close()


def register_thunderlink(
    *,
    route: Callable[..., Any],
    itype: Any,
    discord_request: Callable[..., Any],
    setting: Callable[[str, str], str],
    guild_id: str,
    log: Any,
) -> bool:
    """Registra los handlers de ThunderLink en el router de gateway_bot.py."""
    if not MYSQL_AVAILABLE:
        log.warning("ThunderLink desactivado en Fabio: falta instalar 'mysql-connector-python'.")
        return False

    db_host = setting("THUNDERLINK_DB_HOST", "")
    db_port = int(setting("THUNDERLINK_DB_PORT", "3306") or "3306")
    db_name = setting("THUNDERLINK_DB_NAME", "s114753_discordlink")
    db_user = setting("THUNDERLINK_DB_USER", "")
    db_pass = setting("THUNDERLINK_DB_PASS", "")
    min_age_days = int(setting("THUNDERLINK_MIN_AGE_DAYS", "14") or "14")
    verified_role_id = setting("THUNDERLINK_VERIFIED_ROLE_ID", "")

    if not db_host or not db_user or not db_pass:
        log.info("ThunderLink en espera: configura THUNDERLINK_DB_HOST, THUNDERLINK_DB_USER y THUNDERLINK_DB_PASS en .env.")
        return False

    try:
        store = ThunderLinkStore(db_host, db_port, db_name, db_user, db_pass)
    except Exception as exc:
        log.error("ThunderLink no pudo inicializar el pool MySQL: %s", exc)
        return False

    @route(itype.COMPONENT, "tl_open_link_modal")
    async def on_open_link_modal(inter: Any) -> None:
        age = snowflake_age_days(inter.user_id)
        if age < min_age_days:
            await asyncio.to_thread(store.log_fail_age, inter.user_id, age)
            await inter.reply(
                f"⛔ Tu cuenta de Discord debe tener al menos **{min_age_days} días** de antigüedad para vincularse "
                f"(antigüedad actual: **{int(age)} días**).",
                ephemeral=True,
            )
            return

        modal = {
            "title": "Vincular Cuenta · ThunderMC",
            "custom_id": "tl_submit_code",
            "components": [
                {
                    "type": 1,
                    "components": [
                        {
                            "type": 4,
                            "custom_id": "otp_code",
                            "label": "Código generado con /discordlink",
                            "style": 1,
                            "min_length": 6,
                            "max_length": 12,
                            "placeholder": "Ej: A7K9P2QX",
                            "required": True,
                        }
                    ],
                }
            ],
        }
        await inter.open_modal(modal)

    @route(itype.MODAL_SUBMIT, "tl_submit_code")
    async def on_submit_code(inter: Any) -> None:
        await inter.defer(ephemeral=True)

        age = snowflake_age_days(inter.user_id)
        if age < min_age_days:
            await asyncio.to_thread(store.log_fail_age, inter.user_id, age)
            await inter.edit_original(
                {"content": f"⛔ Tu cuenta de Discord necesita mínimo **{min_age_days} días** de antigüedad."}
            )
            return

        code = (inter.modal_values().get("otp_code") or "").strip().upper()
        if not code:
            await inter.edit_original({"content": "❌ Debes introducir el código generado en el servidor."})
            return

        status, data = await asyncio.to_thread(store.verify_and_link, code, inter.user_id, inter.user_name)

        if status == "ALREADY_LINKED_DISCORD":
            await inter.edit_original(
                {
                    "content": f"⚠️ Tu Discord ya está vinculado a la cuenta **{data['mc_name']}**. "
                               "Si quieres cambiarla, ejecuta `/desvincular confirmar` dentro del servidor."
                }
            )
            return

        if status == "CODE_NOT_FOUND":
            await inter.edit_original(
                {"content": "❌ Código inválido. Ejecuta `/discordlink` dentro de Minecraft para obtener uno nuevo."}
            )
            return

        if status == "CODE_EXPIRED":
            await inter.edit_original(
                {"content": "⌛ Ese código ha expirado. Ejecuta `/discordlink` de nuevo para generar otro."}
            )
            return

        if status == "TOO_MANY_ATTEMPTS":
            await inter.edit_original(
                {"content": "🚫 Código invalidado por exceso de intentos. Genera uno nuevo con `/discordlink`."}
            )
            return

        if status == "COOLDOWN_ACTIVE":
            await inter.edit_original(
                {"content": f"⏳ Esa cuenta de Minecraft está en cooldown de desvinculación hasta `{data['cooldown_until']}`."}
            )
            return

        # Vinculación exitosa: asignar rol verificado si está configurado
        role_note = ""
        if verified_role_id:
            try:
                await discord_request(
                    "PUT",
                    f"/guilds/{guild_id}/members/{inter.user_id}/roles/{verified_role_id}",
                )
                role_note = "\n🎖️ Rol de **Verificado** asignado."
            except Exception as exc:
                log.warning("ThunderLink no pudo asignar rol verificado a %s: %s", inter.user_id, exc)
                role_note = "\n⚠️ Vinculación completada, pero no se pudo asignar el rol automáticamente."

        platform = "Bedrock (Floodgate)" if data["is_bedrock"] else "Java Edition"
        embed = {
            "title": "⚡ CUENTA VINCULADA CORRECTAMENTE",
            "color": THUNDER_YELLOW,
            "description": (
                f"Tu cuenta de Discord ha quedado enlazada con **ThunderMC**.\n\n"
                f"**Jugador:** `{data['mc_name']}`\n"
                f"**Plataforma:** {platform}{role_note}"
            ),
            "thumbnail": {"url": f"https://mc-heads.net/avatar/{data['mc_uuid']}/128"},
            "footer": {"text": "ThunderLink · Sistema de Identidad ThunderMC"},
        }
        await inter.edit_original({"embeds": [embed]})
        log.info("ThunderLink: %s (%s) vinculado con %s (%s)", inter.user_name, inter.user_id, data["mc_name"], data["mc_uuid"])

    @route(itype.COMPONENT, "tl_check_status")
    async def on_check_status(inter: Any) -> None:
        await inter.defer(ephemeral=True)
        row = await asyncio.to_thread(store.get_link_by_discord, inter.user_id)
        if not row:
            await inter.edit_original(
                {
                    "content": "❌ Tu cuenta de Discord **no está vinculada** todavía.\n"
                               "Entra a ThunderMC, ejecuta `/discordlink` y pulsa **Vincular Cuenta**."
                }
            )
            return

        platform = "Bedrock" if row["is_bedrock"] else "Java"
        embed = {
            "title": "⚡ ESTADO DE VINCULACIÓN",
            "color": COLOR_SUCCESS,
            "description": (
                f"**Jugador:** `{row['mc_name']}`\n"
                f"**Plataforma:** {platform}\n"
                f"**Vinculado desde:** `{row['linked_at']}`"
            ),
            "thumbnail": {"url": f"https://mc-heads.net/avatar/{row['mc_uuid']}/128"},
        }
        await inter.edit_original({"embeds": [embed]})

    log.info("ThunderLink activado en Fabio (min_age=%dd, role=%s).", min_age_days, verified_role_id or "ninguno")
    return True
