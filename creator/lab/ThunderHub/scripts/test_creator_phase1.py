"""
Suite de verificacion automatizada para Fase 1 de El Creador (ThunderHub).
Usa un directorio THUNDERHUB_DATA_DIR temporal aislado para no contaminar data/thunderhub.db.
"""
from __future__ import annotations

import asyncio
import json
import os
import sys
import tempfile
from pathlib import Path
from unittest.mock import AsyncMock, patch

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))

TMP_DATA = Path(tempfile.mkdtemp(prefix="thunderhub_creator_test_"))
os.environ["THUNDERHUB_DATA_DIR"] = str(TMP_DATA)
os.environ["THUNDERHUB_ADMIN_USER"] = "TestAdmin"
os.environ["THUNDERHUB_ADMIN_PASS"] = "TestPass1234!"

from app import (  # noqa: E402
    batch_forge,
    creator_pipeline,
    creator_registry,
    creator_validators,
    db,
    feedback_compiler,
    gemini_client,
    session_engine,
    thunder_brain,
)


async def run_all_tests() -> None:
    print(f"[1/6] Inicializando DB aislada en {TMP_DATA}...")
    db.init_db()
    thunder_brain.ensure_brain_seeded()
    seeded = creator_registry.ensure_creator_seeded()
    assert seeded == 6, f"Esperados 6 creadores sembrados, fueron {seeded}"

    creators = creator_registry.list_creators_summary()
    active_slugs = {c["slug"] for c in creators if c["phase"] == "active"}
    assert active_slugs == {"menus", "items", "lores"}, f"Activos inesperados: {active_slugs}"
    print("  OK: 6 Creadores sembrados (menus, items, lores activos; models_3d, sprites, plugins Fase 2/3).")

    print("[2/6] Verificando determinismo de Prefix Cache (SHA-256 estable)...")
    p1, h1, v1 = creator_registry.build_static_prefix("menus", modality="survival", extra_seed_examples=["Ejemplo A"])
    p2, h2, v2 = creator_registry.build_static_prefix("menus", modality="survival", extra_seed_examples=["Ejemplo A"])
    assert h1 == h2 and v1 == v2 and p1 == p2, "El prefijo estatico cambio entre llamadas (romperia Prompt Cache!)"
    print(f"  OK: Prefix hash identico ({h1}), ~{gemini_client.estimate_tokens(p1)} tokens.")

    print("[3/6] Verificando Compiladores Compact-DSL y Validadores 0-Token...")
    # Menus: bueno vs roto
    good_menu_dsl = {
        "title": "Forja Survival",
        "menu_title": "&0&l|&r &0Forja » &#FFF275Mejoras",
        "open_command": "forja_survival",
        "size": 36,
        "textured": True,
        "items": [
            {"key": "Btn_Mejorar", "slot": 13, "material": "ANVIL", "name": "&#FEEB00Mejorar Arma", "glow": True, "lore": ["&8Forja de reliquias", "", " &8| &fCoste: &#34B0F325 Almas", "", "&7▶ Click para forjar"], "commands": ["[sound] UI_BUTTON_CLICK"]},
            {"key": "Volver", "slot": 31, "material": "DARK_OAK_DOOR", "name": "&cCerrar", "lore": ["&7Salir"], "commands": ["[close]", "[sound] BLOCK_NOTE_BLOCK_BASS"]},
            {"key": "Balance", "slot": 35, "material": "head-%player_name%", "name": "&#FFF275Tu Economia", "lore": [" &8| &fDinero: &#59E91F$%vault_eco_balance_formatted%"], "commands": ["[sound] UI_BUTTON_CLICK"]},
        ],
    }
    m_yml, m_prev = creator_validators.compile_artifact("menus", good_menu_dsl, "survival")
    m_val = creator_validators.validate_artifact("menus", good_menu_dsl, m_yml, m_prev)
    assert m_val["passed"], f"Menu valido fallo: {m_val}"
    assert m_prev["texture_data_url"].startswith("data:image/png;base64,"), "Falta textura PNG 256x256"

    bad_menu_dsl = {
        "title": "Menu Roto",
        "size": 36,
        "items": [
            {"key": "A", "slot": 10, "material": "STONE", "name": "A"},
            {"key": "B", "slot": 10, "material": "DIRT", "name": "B"},
        ],
    }
    bm_yml, bm_prev = creator_validators.compile_artifact("menus", bad_menu_dsl, "survival")
    bm_val = creator_validators.validate_artifact("menus", bad_menu_dsl, bm_yml + "\nhide_attributes: true\n", bm_prev)
    assert not bm_val["passed"] and len(bm_val["p0_errors"]) >= 2, f"Debio bloquear colision + flag legacy: {bm_val}"

    # Items: bueno vs power creep
    good_item_dsl = {
        "id": "hoja_rayo",
        "name": "Hoja del Rayo",
        "material": "DIAMOND_SWORD",
        "rarity": "EPICA",
        "category": "weapon",
        "attack_damage": 9.0,
        "attack_speed": 1.6,
        "enchantments": {"SHARPNESS": 4, "UNBREAKING": 3},
        "ability": {"name": "Pulso", "trigger": "3er golpe", "cooldown_seconds": 8, "effect": "+3 dano magico"},
        "flavor_lines": ["&7&oTemplada en tormenta."],
    }
    i_yml, i_prev = creator_validators.compile_artifact("items", good_item_dsl, "survival")
    i_val = creator_validators.validate_artifact("items", good_item_dsl, i_yml, i_prev)
    assert i_val["passed"], f"Item valido fallo: {i_val}"
    assert i_prev["lore"][0].startswith(" &8⁂ "), "Falta linea oficial de calidad con 1 espacio"
    assert i_prev["combat_math"]["ttk_pvp_seconds"] > 1.5

    broken_item_dsl = {**good_item_dsl, "enchantments": {"SHARPNESS": 10, "KNOCKBACK": 15}, "ability": {"name": "Spam", "cooldown_seconds": 0}}
    bi_yml, bi_prev = creator_validators.compile_artifact("items", broken_item_dsl, "survival")
    bi_val = creator_validators.validate_artifact("items", broken_item_dsl, bi_yml, bi_prev)
    assert not bi_val["passed"] and len(bi_val["p0_errors"]) >= 3, f"Debio bloquear power creep: {bi_val}"

    # Lores: ancho ok vs linea gigante + dialogo NPC
    good_lore_dsl = {"mode": "item_lore", "title": "Nucleo Solar", "rarity": "DIVINA", "lines": [" &8| &fBono: &#FEEB00+10% XP", "", "&7&oArde sin consumir el hierro."]}
    l_yml, l_prev = creator_validators.compile_artifact("lores", good_lore_dsl, "survival")
    l_val = creator_validators.validate_artifact("lores", good_lore_dsl, l_yml, l_prev)
    assert l_val["passed"], f"Lore valido fallo: {l_val}"

    wide_lore_dsl = {"mode": "item_lore", "title": "Mal Lore", "lines": ["Esta linea excede exageradamente los sesenta caracteres visibles y rompe moviles Bedrock"]}
    wl_yml, wl_prev = creator_validators.compile_artifact("lores", wide_lore_dsl, "survival")
    wl_val = creator_validators.validate_artifact("lores", wide_lore_dsl, wl_yml, wl_prev)
    assert not wl_val["passed"], "Debio bloquear linea > 48 chars"
    print("  OK: Validadores 0-token (Menus, Items EHP/TTK + Power Creep, Lores) verificados.")

    print("[4/7] Simulando Pipeline 6 Etapas con Gemini API Mock (incluyendo Grounded Reflexion)...")
    gemini_client.save_settings({"engine_mode": "gemini_api"})
    call_counter = {"n": 0}

    async def fake_gemini(**kwargs):
        call_counter["n"] += 1
        up = kwargs["user_prompt"]
        base_meta = {"model": "gemini-2.5-flash-lite", "input_tokens": 900, "cached_tokens": 700, "output_tokens": 300, "latency_ms": 120, "prefix_sha256": "abc"}
        if "ETAPA 1" in up:
            return {**base_meta, "data": {"sketches": [
                {"label": "A", "name": "Clasico", "angle": "Simetrico", "summary": "4 filas limpias", "key_highlights": ["Aire visual"]},
                {"label": "B", "name": "Progresivo", "angle": "Hitos", "summary": "6 filas track", "key_highlights": ["Hitos"]},
                {"label": "C", "name": "Movil", "angle": "Bedrock", "summary": "Minimalista", "key_highlights": ["Claro"]},
            ]}}
        if "AUTO-CORRECCION" in up:
            return {**base_meta, "model": "gemini-2.5-flash", "data": good_menu_dsl}
        if "ETAPA 2" in up:
            return {**base_meta, "model": "gemini-2.5-flash", "data": bad_menu_dsl}  # Falla a proposito para probar Etapa 3 auto-fix!
        if "ETAPA 3" in up:
            has_err = '"passed": false' in up
            return {**base_meta, "data": {"approved": not has_err, "severity": "P0" if has_err else "NONE", "p0_findings": ["Colision slot 10"] if has_err else [], "fix_instructions": "Separar slots y anadir puerta volver"}}
        if "RE-EJECUCION QUIRURGICA" in up:
            return {**base_meta, "data": {**good_menu_dsl, "title": "Forja Survival Pulida"}}
        if "ETAPA 4" in up:
            return {**base_meta, "data": {"visual_score_10": 9.0, "ux_notes": ["Paleta coherente"], "patched_dsl": None}}
        if "CREACION EN MASA" in up:
            # Devolver 7 a proposito para verificar el recorte estricto a 5!
            return {**base_meta, "data": {"designs": [{**good_item_dsl, "id": f"item_{i}", "name": f"Espada #{i}"} for i in range(1, 8)]}}
        if "EVOLUCION DE SKILL" in up:
            return {**base_meta, "data": {
                "new_system_prompt_md": "# Creador Acertado de Items v1.1\n\n## Reglas Refinadas\n1. Mantener Sharpness <= 6 y lore compacto <= 36 chars.\n2. Evitar mecanicas aburridas en rareza MITICA.",
                "root_causes": ["Mecanicas repetitivas en lotes"],
                "changes_made": ["Reforzada regla de sinergias horizontales"],
                "merged_or_pruned": ["Fusionadas reglas de lore"],
                "diff_summary": "v1.1 refuerza sinergias horizontales y comprime prompt.",
                "shadow_eval": {"old_score_10": 7.5, "new_score_10": 8.9, "regressions_risk": "Bajo"},
            }}
        raise AssertionError(f"Prompt inesperado: {up[:120]}")

    with patch.object(gemini_client, "generate_json", new=AsyncMock(side_effect=fake_gemini)):
        run = await creator_pipeline.start_run(creator_slug="menus", title="Forja Test", prompt="Menu de forja survival", modality="survival")
        assert run["status"] == "awaiting_sketch_selection" and len(run["sketches"]) == 3
        run2 = await creator_pipeline.continue_from_sketch(run_id=run["id"], sketch_idx=0, steer_notes="Con textura")
        assert run2["status"] == "awaiting_final_review"
        assert run2["final_artifact"]["validator_report"]["passed"], "Auto-fix Etapa 3 debio dejar el menu valido!"
        # Re-ejecucion quirurgica Etapa 4
        run3 = await creator_pipeline.rerun_stage(run_id=run["id"], stage_num=4, instruction="Ajusta titulo")
        assert run3["final_artifact"]["dsl"]["title"] == "Forja Survival Pulida"
        exp = creator_pipeline.export_run_to_lab(run["id"], actor="TestAdmin")
        assert (TMP_DATA / "storage" / "lab" / exp["lab_slug"] / "gui_preview.json").is_file()
        print(f"  OK: Pipeline 6 etapas + Grounded Reflexion auto-fix + Rerun Etapa 4 + Export Lab ({exp['lab_slug']}).")

        print("[5/6] Verificando Creacion en Masa por Micro-Lotes de 5 con Pausa Obligatoria...")
        batch = await batch_forge.start_batch_session(creator_slug="items", title="Lote Espadas", topic_brief="Espadas electricas survival", modality="survival")
        assert batch["status"] == "awaiting_validation", "Debe pausar obligatoriamente tras Ronda 1"
        assert len(batch["current_round_artifacts"]) == 5, f"Deben ser EXACTAMENTE 5 (recortando 7->5), fueron {len(batch['current_round_artifacts'])}"

        # Intentar continuar SIN validar nada debe lanzar error!
        blocked = False
        try:
            await batch_forge.continue_next_round(batch_id=batch["id"], steer_note="mas")
        except ValueError:
            blocked = True
        assert blocked, "ERROR CRITICO: permitio continuar a la siguiente tanda sin validar la ronda actual!"

        # Validar 2 disenos (1 Oro 9.5/10, 1 Rechazado 2/10) y continuar a Ronda 2
        art1 = batch["current_round_artifacts"][0]["id"]
        art2 = batch["current_round_artifacts"][1]["id"]
        fb_gold = batch_forge.record_artifact_feedback(artifact_id=art1, verdict="golden", soma_scores={"global": 9.5}, comment="Muy buena sinergia")
        assert 0 < fb_gold["metrics"]["mastery_score"] <= 100
        batch_forge.record_artifact_feedback(artifact_id=art2, verdict="rejected", soma_scores={"global": 2}, reason_tags=["mecanica_aburrida"], comment="Demasiado basica")

        batch2 = await batch_forge.continue_next_round(batch_id=batch["id"], steer_note="Mas creatividad en pasivas")
        assert batch2["round_num"] == 2 and batch2["status"] == "awaiting_validation"
        assert len(batch2["current_round_artifacts"]) == 5 and batch2["total_generated"] == 10
        batch_forge.stop_batch_session(batch["id"])
        print("  OK: Tanda de 5 estricta, bloqueo sin validacion, inyeccion de feedback en Ronda 2 y pausa obligatoria OK.")

        print("[6/6] Verificando Feedback Compiler (v1.0 -> v1.1 candidata -> Promover -> Rollback)...")
        comp = await feedback_compiler.compile_skill_evolution(creator_slug="items", extra_directive="Priorizar sinergias unicas", actor="TestAdmin")
        assert comp["version_tag"] == "v1.1" and comp["status"] == "candidate"
        assert "SKILL_v1.0.md" in comp["eval_details"]["unified_diff"]

        prom = feedback_compiler.promote_skill_version("items", comp["version_id"], actor="TestAdmin")
        assert prom["version_tag"] == "v1.1"
        det = creator_registry.get_creator_detail("items")
        assert det["active_version"]["version_tag"] == "v1.1" and det["pending_feedback_count"] == 0

        # Rollback a v1.0
        v10 = next(v for v in det["versions"] if v["version_tag"] == "v1.0")
        rb = feedback_compiler.promote_skill_version("items", v10["id"], actor="TestAdmin")
        assert rb["version_tag"] == "v1.0"
        print("  OK: Compilador de evolucion, Diff, Promocion 1-clic y Rollback verificados.")

    print("[7/7] Verificando Modo Sesion Local (Jordan / 0 API Key) E2E...")
    gemini_client.save_settings({"engine_mode": "session"})
    assert gemini_client.is_session_mode()

    # Pipeline en modo sesion
    srun = await creator_pipeline.start_run(creator_slug="menus", title="Forja Sesion", prompt="Menu forja sin API key", modality="survival")
    assert srun["status"] == "awaiting_session" and srun["pending_session_job"]["job_type"] == "pipeline_sketches"
    j1 = srun["pending_session_job"]["id"]
    session_engine.complete_job(j1, {"sketches": [{"label": "A", "name": "Forja Limpia", "angle": "Simetrico", "summary": "4 filas limpias", "key_highlights": ["Claro"]}]})
    srun_g1 = creator_pipeline.get_run_detail(srun["id"])
    assert srun_g1["status"] == "awaiting_sketch_selection"

    srun_b = await creator_pipeline.continue_from_sketch(run_id=srun["id"], sketch_idx=0, steer_notes="Con textura")
    assert srun_b["status"] == "awaiting_session" and srun_b["pending_session_job"]["job_type"] == "pipeline_build"
    session_engine.complete_job(srun_b["pending_session_job"]["id"], {"dsl": good_menu_dsl, "red_team": {"approved": True, "severity": "NONE", "p0_findings": []}, "visual_ux": {"visual_score_10": 9.4, "ux_notes": ["OK"]}})
    srun_g2 = creator_pipeline.get_run_detail(srun["id"])
    assert srun_g2["status"] == "awaiting_final_review" and srun_g2["final_artifact"]["validator_report"]["passed"]

    # Batch x5 en modo sesion
    sb = await batch_forge.start_batch_session(creator_slug="items", title="Lote Sesion", topic_brief="Armas electricas sin API key", modality="survival")
    assert sb["status"] == "generating" and sb["pending_session_job"]["job_type"] == "batch_start"
    session_engine.complete_job(sb["pending_session_job"]["id"], {"designs": [{**good_item_dsl, "id": f"ses_{i}", "name": f"Reliquia #{i}"} for i in range(1, 7)]})
    sb_r1 = batch_forge.get_batch_detail(sb["id"])
    assert sb_r1["status"] == "awaiting_validation" and len(sb_r1["current_round_artifacts"]) == 5
    batch_forge.record_artifact_feedback(artifact_id=sb_r1["current_round_artifacts"][0]["id"], verdict="golden", soma_scores={"global": 9}, comment="Top")
    sb_r2q = await batch_forge.continue_next_round(batch_id=sb["id"], steer_note="Mas defensivas")
    assert sb_r2q["pending_session_job"]["job_type"] == "batch_continue"
    session_engine.complete_job(sb_r2q["pending_session_job"]["id"], {"designs": [{**good_item_dsl, "id": f"ses2_{i}", "name": f"Escudo #{i}"} for i in range(1, 6)]})
    sb_r2 = batch_forge.get_batch_detail(sb["id"])
    assert sb_r2["round_num"] == 2 and sb_r2["total_generated"] == 10 and sb_r2["status"] == "awaiting_validation"

    # Compilador skill en modo sesion
    sev = await feedback_compiler.compile_skill_evolution(creator_slug="items", extra_directive="Priorizar sinergias", actor="TestAdmin")
    assert sev["queued"] and sev["session_job"]["job_type"] == "skill_compile"
    ev_done = session_engine.complete_job(sev["session_job"]["id"], {
        "new_system_prompt_md": "# Creador Acertado de Items v1.2\n\n## Reglas Refinadas en Sesion\n1. Sinergias horizontales limpias y lore compacto <=36 chars.",
        "root_causes": ["Prueba sesion"],
        "changes_made": ["Refinado sin API key"],
        "merged_or_pruned": [],
        "diff_summary": "v1.2 compilada en sesion local",
        "shadow_eval": {"old_score_10": 8.0, "new_score_10": 9.1, "regressions_risk": "Bajo"},
    })
    assert ev_done["result"]["version_tag"] == "v1.2" and ev_done["result"]["status"] == "candidate"
    print("  OK: Modo Sesion Local (Pipeline + Batch x5 + Feedback Compiler sin API Key) verificado al 100%.")

    print("\n=== TODOS LOS TESTS DE FASE 1 + MODO SESION PASARON AL 100% ===")


if __name__ == "__main__":
    asyncio.run(run_all_tests())
