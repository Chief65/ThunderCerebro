#!/usr/bin/env python3
"""
Puente CLI local entre la sesion activa de Jordan (Antigravity) y El Creador de ThunderHub.
Permite operar 100% sin API key externa:
  - python scripts/session_bridge.py list
  - python scripts/session_bridge.py show <job_id>
  - python scripts/session_bridge.py complete <job_id> <ruta_json>
  - python scripts/session_bridge.py cancel <job_id>
  - python scripts/session_bridge.py status
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))

from app import batch_forge, creator_pipeline, creator_registry, db, gemini_client, session_engine, thunder_brain  # noqa: E402


def _boot() -> None:
    db.init_db()
    thunder_brain.ensure_brain_seeded()
    creator_registry.ensure_creator_seeded()


def cmd_list(args: argparse.Namespace) -> None:
    jobs = session_engine.list_jobs(status=None if args.all else "pending", limit=30, include_prompts=False)
    if not jobs:
        print("No hay encargos pendientes en la cola de sesion.")
        return
    for j in jobs:
        print(
            f"[Job #{j['id']}] {j['status'].upper():9s} | {j['job_type']:18s} | "
            f"{j['creator_slug']:8s} | target=#{j['target_id']} | {j['title']} "
            f"(~{j['prefix_est_tokens']}+{j['prompt_est_tokens']} tok)"
        )


def cmd_show(args: argparse.Namespace) -> None:
    job = session_engine.get_job(args.job_id, include_prompts=True)
    if not job:
        print(f"Error: Job #{args.job_id} no encontrado.", file=sys.stderr)
        sys.exit(1)
    print(f"=== JOB #{job['id']} ({job['job_type']} · {job['creator_slug']} · {job['status']}) ===")
    print(f"Titulo: {job['title']}")
    print(f"Meta  : {json.dumps(job['meta'], ensure_ascii=False)}")
    if not args.prompt_only:
        print("\n--- SYSTEM PREFIX (SKILL + CEREBRO ADN + GOLDEN/ANTI) ---")
        print(job["system_prefix"])
    print("\n--- USER PROMPT ---")
    print(job["user_prompt"])


def cmd_complete(args: argparse.Namespace) -> None:
    src = Path(args.json_file)
    if not src.is_file():
        print(f"Error: archivo JSON no encontrado: {src}", file=sys.stderr)
        sys.exit(1)
    raw_text = src.read_text(encoding="utf-8")
    out = session_engine.complete_job(args.job_id, raw_text, model_label=args.model_label)
    res = out["result"]
    jtype = out["job"]["job_type"]
    print(f"OK: Job #{args.job_id} ({jtype}) completado e inyectado en ThunderHub.")

    if jtype in ("batch_start", "batch_continue"):
        arts = res.get("current_round_artifacts") or []
        print(f"Lote #{res['id']} Ronda #{res['round_num']} -> {len(arts)} disenos PAUSADOS en awaiting_validation:")
        for a in arts:
            vr = a.get("validator_report") or {}
            p0 = len(vr.get("p0_errors") or [])
            p1 = len(vr.get("p1_warnings") or [])
            print(f"  - [{a['variant_label']}] {a['title']} | 0-Token: {vr.get('score_100', 0)}/100 ({'OK' if vr.get('passed') else f'P0={p0}'}, P1={p1})")
    elif jtype == "pipeline_sketches":
        sks = res.get("sketches") or []
        print(f"Run #{res['id']} -> {len(sks)} sketches listos en Gate #1 (awaiting_sketch_selection).")
    elif jtype in ("pipeline_build", "pipeline_rerun"):
        art = res.get("final_artifact") or {}
        vr = art.get("validator_report") or {}
        print(f"Run #{res['id']} -> Artefacto #{art.get('id')} listo en Gate #2 | 0-Token: {vr.get('score_100', 0)}/100 (passed={vr.get('passed')})")
        if vr.get("p0_errors"):
            print("  ERRORES P0:", vr["p0_errors"])
    elif jtype == "skill_compile":
        ed = res.get("eval_details") or {}
        print(f"Skill candidata {res['version_tag']} creada (delta={ed.get('delta_tokens')} tok). Lista para Promover en 1 clic.")


def cmd_cancel(args: argparse.Namespace) -> None:
    out = session_engine.cancel_job(args.job_id)
    print(f"Cancelado Job #{out['id']} ({out['job_type']}).")


def cmd_status(_: argparse.Namespace) -> None:
    s = gemini_client.get_settings()
    pending = session_engine.list_jobs(status="pending", limit=20)
    creators = creator_registry.list_creators_summary()
    runs = creator_pipeline.list_runs(limit=5)
    batches = batch_forge.list_batch_jobs(limit=5)
    print(f"Motor activo : {s.get('engine_mode')} (batch_size={s.get('batch_round_size')})")
    print(f"Cola sesion  : {len(pending)} encargos pendientes")
    for c in creators:
        if c["phase"] == "active":
            print(f"  * {c['slug']:8s} {c['active_version_tag']} | maestria={c['mastery_score']}% | oro={c['golden_count']} | anti={c['anti_count']} | fb_pendiente={c['pending_feedback_count']}")
    if runs:
        print("Ultimos runs :", ", ".join(f"#{r['id']}({r['status']})" for r in runs))
    if batches:
        print("Ultimos lotes:", ", ".join(f"#{b['id']} R{b['round_num']}({b['status']})" for b in batches))


def main() -> None:
    _boot()
    p = argparse.ArgumentParser(description="Puente local de sesion para El Creador (ThunderHub)")
    sub = p.add_subparsers(dest="cmd", required=True)

    p_list = sub.add_parser("list", help="Lista encargos de la cola de sesion")
    p_list.add_argument("--all", action="store_true", help="Mostrar tambien completados/cancelados")
    p_list.set_defaults(func=cmd_list)

    p_show = sub.add_parser("show", help="Muestra el prompt completo de un encargo")
    p_show.add_argument("job_id", type=int)
    p_show.add_argument("--prompt-only", action="store_true")
    p_show.set_defaults(func=cmd_show)

    p_comp = sub.add_parser("complete", help="Inyecta la respuesta JSON y ejecuta validadores 0-token")
    p_comp.add_argument("job_id", type=int)
    p_comp.add_argument("json_file", type=str)
    p_comp.add_argument("--model-label", default="sesion-jordan")
    p_comp.set_defaults(func=cmd_complete)

    p_canc = sub.add_parser("cancel", help="Cancela un encargo pendiente")
    p_canc.add_argument("job_id", type=int)
    p_canc.set_defaults(func=cmd_cancel)

    p_st = sub.add_parser("status", help="Resumen de estado de El Creador")
    p_st.set_defaults(func=cmd_status)

    args = p.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
