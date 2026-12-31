from __future__ import annotations

import secrets
import sqlite3
import time
from contextlib import contextmanager
from typing import Iterator

from . import config
from .security import hash_password

SCHEMA_SQL = """
PRAGMA journal_mode=WAL;
PRAGMA foreign_keys=ON;

CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    username TEXT NOT NULL UNIQUE COLLATE NOCASE,
    display_name TEXT NOT NULL,
    role TEXT NOT NULL CHECK(role IN ('ADMIN', 'DEV', 'BUILDER', 'VIEWER')),
    password_hash TEXT NOT NULL,
    is_active INTEGER NOT NULL DEFAULT 1,
    must_change_password INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    created_by TEXT NOT NULL DEFAULT 'system',
    last_login_at INTEGER
);

CREATE TABLE IF NOT EXISTS sessions (
    token_hash TEXT PRIMARY KEY,
    user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    csrf_token TEXT NOT NULL,
    ip_address TEXT,
    user_agent TEXT,
    created_at INTEGER NOT NULL,
    expires_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_sessions_user ON sessions(user_id);
CREATE INDEX IF NOT EXISTS idx_sessions_exp ON sessions(expires_at);

CREATE TABLE IF NOT EXISTS audit_logs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    created_at INTEGER NOT NULL,
    actor_username TEXT NOT NULL,
    actor_role TEXT NOT NULL,
    action TEXT NOT NULL,
    target TEXT NOT NULL DEFAULT '',
    details TEXT NOT NULL DEFAULT '',
    ip_address TEXT NOT NULL DEFAULT ''
);
CREATE INDEX IF NOT EXISTS idx_audit_time ON audit_logs(created_at DESC);

CREATE TABLE IF NOT EXISTS plugins (
    slug TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    version TEXT NOT NULL DEFAULT '1.0.0',
    mc_version TEXT NOT NULL DEFAULT '1.21.11',
    category TEXT NOT NULL DEFAULT 'Core',
    status TEXT NOT NULL DEFAULT 'active',
    description TEXT NOT NULL DEFAULT '',
    main_class TEXT NOT NULL DEFAULT '',
    dependencies TEXT NOT NULL DEFAULT '[]',
    commands_json TEXT NOT NULL DEFAULT '[]',
    permissions_json TEXT NOT NULL DEFAULT '[]',
    deployed_servers TEXT NOT NULL DEFAULT '[]',
    updated_at INTEGER NOT NULL,
    updated_by TEXT NOT NULL DEFAULT 'system'
);

CREATE TABLE IF NOT EXISTS plugin_releases (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    plugin_slug TEXT NOT NULL REFERENCES plugins(slug) ON DELETE CASCADE,
    version TEXT NOT NULL,
    filename TEXT NOT NULL,
    sha256 TEXT NOT NULL,
    size_bytes INTEGER NOT NULL,
    changelog TEXT NOT NULL DEFAULT '',
    uploaded_by TEXT NOT NULL,
    created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_releases_plugin ON plugin_releases(plugin_slug, created_at DESC);

CREATE TABLE IF NOT EXISTS models (
    slug TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    target TEXT NOT NULL CHECK(target IN ('itemsadder', 'modelengine')),
    namespace TEXT NOT NULL DEFAULT 'thunder_weapons',
    material TEXT NOT NULL DEFAULT '',
    command TEXT NOT NULL DEFAULT '',
    category TEXT NOT NULL DEFAULT 'Asset',
    bones INTEGER NOT NULL DEFAULT 0,
    cubes INTEGER NOT NULL DEFAULT 0,
    animations_json TEXT NOT NULL DEFAULT '[]',
    size_bytes INTEGER NOT NULL DEFAULT 0,
    source_format TEXT NOT NULL DEFAULT 'java_block',
    model_file TEXT NOT NULL,
    textures_json TEXT NOT NULL DEFAULT '[]',
    notes TEXT NOT NULL DEFAULT '',
    created_at INTEGER NOT NULL,
    created_by TEXT NOT NULL DEFAULT 'system'
);

CREATE TABLE IF NOT EXISTS skills (
    slug TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'General',
    description TEXT NOT NULL DEFAULT '',
    triggers TEXT NOT NULL DEFAULT '',
    has_scripts INTEGER NOT NULL DEFAULT 0,
    updated_at INTEGER NOT NULL,
    updated_by TEXT NOT NULL DEFAULT 'system'
);

CREATE TABLE IF NOT EXISTS lab_projects (
    slug TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    kind TEXT NOT NULL DEFAULT 'experiment',
    status TEXT NOT NULL DEFAULT 'active',
    description TEXT NOT NULL DEFAULT '',
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    created_by TEXT NOT NULL DEFAULT 'system'
);

CREATE TABLE IF NOT EXISTS brain_rules (
    slug TEXT PRIMARY KEY,
    domain TEXT NOT NULL DEFAULT 'general',
    title TEXT NOT NULL,
    priority INTEGER NOT NULL DEFAULT 50,
    summary TEXT NOT NULL DEFAULT '',
    content TEXT NOT NULL DEFAULT '',
    is_active INTEGER NOT NULL DEFAULT 1,
    updated_at INTEGER NOT NULL,
    updated_by TEXT NOT NULL DEFAULT 'system'
);
CREATE INDEX IF NOT EXISTS idx_brain_domain ON brain_rules(domain, priority DESC);

-- ============================================================================
-- MODULO EL CREADOR (6 Especialistas, Pipeline 6 Etapas, Micro-Lotes 5, Flywheel)
-- ============================================================================

CREATE TABLE IF NOT EXISTS creator_skills (
    slug TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    tagline TEXT NOT NULL DEFAULT '',
    phase TEXT NOT NULL DEFAULT 'active' CHECK(phase IN ('active', 'planned')),
    brain_domains_json TEXT NOT NULL DEFAULT '[]',
    active_version_id INTEGER,
    mastery_score REAL NOT NULL DEFAULT 0.0,
    first_pass_rate REAL NOT NULL DEFAULT 0.0,
    total_runs INTEGER NOT NULL DEFAULT 0,
    total_artifacts INTEGER NOT NULL DEFAULT 0,
    total_input_tokens INTEGER NOT NULL DEFAULT 0,
    total_cached_tokens INTEGER NOT NULL DEFAULT 0,
    total_output_tokens INTEGER NOT NULL DEFAULT 0,
    updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS creator_skill_versions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    creator_slug TEXT NOT NULL REFERENCES creator_skills(slug) ON DELETE CASCADE,
    version_tag TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'candidate' CHECK(status IN ('active', 'candidate', 'archived')),
    system_prompt_md TEXT NOT NULL,
    rubric_json TEXT NOT NULL DEFAULT '{}',
    token_count INTEGER NOT NULL DEFAULT 0,
    eval_score REAL NOT NULL DEFAULT 0.0,
    eval_details_json TEXT NOT NULL DEFAULT '{}',
    diff_summary TEXT NOT NULL DEFAULT '',
    created_by TEXT NOT NULL DEFAULT 'system',
    created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_csv_creator ON creator_skill_versions(creator_slug, created_at DESC);

CREATE TABLE IF NOT EXISTS creator_examples (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    creator_slug TEXT NOT NULL REFERENCES creator_skills(slug) ON DELETE CASCADE,
    kind TEXT NOT NULL CHECK(kind IN ('golden', 'anti')),
    title TEXT NOT NULL,
    tags_json TEXT NOT NULL DEFAULT '[]',
    input_brief TEXT NOT NULL DEFAULT '',
    output_payload TEXT NOT NULL DEFAULT '',
    reason_note TEXT NOT NULL DEFAULT '',
    score REAL NOT NULL DEFAULT 10.0,
    created_by TEXT NOT NULL DEFAULT 'system',
    created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_ce_creator ON creator_examples(creator_slug, kind, score DESC);

CREATE TABLE IF NOT EXISTS creator_runs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    creator_slug TEXT NOT NULL REFERENCES creator_skills(slug) ON DELETE CASCADE,
    skill_version_id INTEGER REFERENCES creator_skill_versions(id),
    title TEXT NOT NULL,
    modality TEXT NOT NULL DEFAULT 'survival',
    lane TEXT NOT NULL DEFAULT 'standard' CHECK(lane IN ('express', 'standard', 'industrial')),
    status TEXT NOT NULL DEFAULT 'pending',
    current_stage INTEGER NOT NULL DEFAULT 0,
    brief_json TEXT NOT NULL DEFAULT '{}',
    prefix_sha256 TEXT NOT NULL DEFAULT '',
    sketches_json TEXT NOT NULL DEFAULT '[]',
    selected_sketch_idx INTEGER,
    final_artifact_id INTEGER,
    lab_project_slug TEXT NOT NULL DEFAULT '',
    total_input_tokens INTEGER NOT NULL DEFAULT 0,
    total_cached_tokens INTEGER NOT NULL DEFAULT 0,
    total_output_tokens INTEGER NOT NULL DEFAULT 0,
    error_message TEXT NOT NULL DEFAULT '',
    created_by TEXT NOT NULL DEFAULT 'system',
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_cr_creator ON creator_runs(creator_slug, updated_at DESC);

CREATE TABLE IF NOT EXISTS creator_run_stages (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    run_id INTEGER NOT NULL REFERENCES creator_runs(id) ON DELETE CASCADE,
    stage_num INTEGER NOT NULL,
    stage_name TEXT NOT NULL,
    model_used TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'pending',
    attempt_num INTEGER NOT NULL DEFAULT 1,
    input_tokens INTEGER NOT NULL DEFAULT 0,
    cached_tokens INTEGER NOT NULL DEFAULT 0,
    output_tokens INTEGER NOT NULL DEFAULT 0,
    latency_ms INTEGER NOT NULL DEFAULT 0,
    validator_report_json TEXT NOT NULL DEFAULT '{}',
    output_json TEXT NOT NULL DEFAULT '{}',
    error_text TEXT NOT NULL DEFAULT '',
    created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_crs_run ON creator_run_stages(run_id, stage_num, attempt_num);

CREATE TABLE IF NOT EXISTS creator_batch_jobs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    creator_slug TEXT NOT NULL REFERENCES creator_skills(slug) ON DELETE CASCADE,
    skill_version_id INTEGER REFERENCES creator_skill_versions(id),
    title TEXT NOT NULL,
    modality TEXT NOT NULL DEFAULT 'survival',
    topic_brief TEXT NOT NULL,
    seed_examples_json TEXT NOT NULL DEFAULT '[]',
    round_num INTEGER NOT NULL DEFAULT 1,
    batch_size INTEGER NOT NULL DEFAULT 5,
    status TEXT NOT NULL DEFAULT 'awaiting_validation' CHECK(status IN ('generating', 'awaiting_validation', 'stopped', 'error')),
    prefix_sha256 TEXT NOT NULL DEFAULT '',
    history_notes_json TEXT NOT NULL DEFAULT '[]',
    total_generated INTEGER NOT NULL DEFAULT 0,
    total_approved INTEGER NOT NULL DEFAULT 0,
    total_rejected INTEGER NOT NULL DEFAULT 0,
    total_input_tokens INTEGER NOT NULL DEFAULT 0,
    total_cached_tokens INTEGER NOT NULL DEFAULT 0,
    total_output_tokens INTEGER NOT NULL DEFAULT 0,
    last_error TEXT NOT NULL DEFAULT '',
    created_by TEXT NOT NULL DEFAULT 'system',
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_cbj_creator ON creator_batch_jobs(creator_slug, updated_at DESC);

CREATE TABLE IF NOT EXISTS creator_artifacts (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    run_id INTEGER REFERENCES creator_runs(id) ON DELETE CASCADE,
    batch_job_id INTEGER REFERENCES creator_batch_jobs(id) ON DELETE CASCADE,
    round_num INTEGER NOT NULL DEFAULT 1,
    creator_slug TEXT NOT NULL REFERENCES creator_skills(slug) ON DELETE CASCADE,
    variant_label TEXT NOT NULL DEFAULT '',
    title TEXT NOT NULL DEFAULT '',
    compact_dsl_json TEXT NOT NULL DEFAULT '{}',
    compiled_output TEXT NOT NULL DEFAULT '',
    preview_json TEXT NOT NULL DEFAULT '{}',
    validator_report_json TEXT NOT NULL DEFAULT '{}',
    triage_state TEXT NOT NULL DEFAULT 'pending' CHECK(triage_state IN ('pending', 'golden', 'approved', 'promoted', 'rejected')),
    promoted_run_id INTEGER,
    created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_ca_batch ON creator_artifacts(batch_job_id, round_num, id);
CREATE INDEX IF NOT EXISTS idx_ca_run ON creator_artifacts(run_id);

CREATE TABLE IF NOT EXISTS creator_feedback (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    artifact_id INTEGER NOT NULL REFERENCES creator_artifacts(id) ON DELETE CASCADE,
    creator_slug TEXT NOT NULL REFERENCES creator_skills(slug) ON DELETE CASCADE,
    skill_version_id INTEGER REFERENCES creator_skill_versions(id),
    verdict TEXT NOT NULL CHECK(verdict IN ('golden', 'approved', 'rejected')),
    soma_json TEXT NOT NULL DEFAULT '{}',
    reason_tags_json TEXT NOT NULL DEFAULT '[]',
    comment TEXT NOT NULL DEFAULT '',
    human_diff_text TEXT NOT NULL DEFAULT '',
    consumed_by_version_id INTEGER,
    created_by TEXT NOT NULL DEFAULT 'system',
    created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_cf_creator ON creator_feedback(creator_slug, consumed_by_version_id, created_at DESC);

CREATE TABLE IF NOT EXISTS creator_session_jobs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    job_type TEXT NOT NULL CHECK(job_type IN (
        'pipeline_sketches', 'pipeline_build', 'pipeline_rerun',
        'batch_start', 'batch_continue', 'skill_compile'
    )),
    creator_slug TEXT NOT NULL REFERENCES creator_skills(slug) ON DELETE CASCADE,
    target_id INTEGER NOT NULL DEFAULT 0,
    title TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'pending' CHECK(status IN ('pending', 'completed', 'failed', 'cancelled')),
    system_prefix TEXT NOT NULL DEFAULT '',
    user_prompt TEXT NOT NULL DEFAULT '',
    meta_json TEXT NOT NULL DEFAULT '{}',
    response_json TEXT NOT NULL DEFAULT '',
    error_text TEXT NOT NULL DEFAULT '',
    created_by TEXT NOT NULL DEFAULT 'system',
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_csj_status ON creator_session_jobs(status, created_at ASC);
"""


def get_conn() -> sqlite3.Connection:
    conn = sqlite3.connect(str(config.DB_PATH), timeout=15.0, check_same_thread=False)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA foreign_keys=ON;")
    return conn


@contextmanager
def db_session() -> Iterator[sqlite3.Connection]:
    conn = get_conn()
    try:
        yield conn
        conn.commit()
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()


def init_db() -> tuple[str | None, str | None]:
    """Inicializa esquema SQLite y asegura que exista al menos el Admin inicial.
    Devuelve (bootstrap_user, bootstrap_pass_plain) solo si se creo el admin en este arranque.
    """
    with db_session() as conn:
        conn.executescript(SCHEMA_SQL)
        # Migracion incremental segura para bases existentes
        p_cols = {r["name"] for r in conn.execute("PRAGMA table_info(plugins)").fetchall()}
        if "deployed_servers" not in p_cols:
            conn.execute("ALTER TABLE plugins ADD COLUMN deployed_servers TEXT NOT NULL DEFAULT '[]'")
        row = conn.execute("SELECT id FROM users WHERE role='ADMIN' LIMIT 1").fetchone()
        if row is not None:
            return None, None

        username = config.ADMIN_BOOTSTRAP_USER
        plain_pass = config.ADMIN_BOOTSTRAP_PASS
        must_change = 0
        if not plain_pass:
            plain_pass = f"Thunder-{secrets.token_urlsafe(9)}"
            must_change = 1

        now = int(time.time())
        conn.execute(
            """
            INSERT INTO users (username, display_name, role, password_hash, is_active, must_change_password, created_at, created_by)
            VALUES (?, ?, 'ADMIN', ?, 1, ?, ?, 'bootstrap')
            """,
            (username, username, hash_password(plain_pass), must_change, now),
        )
        conn.execute(
            """
            INSERT INTO audit_logs (created_at, actor_username, actor_role, action, target, details, ip_address)
            VALUES (?, 'system', 'ADMIN', 'BOOTSTRAP_ADMIN', ?, 'Cuenta administradora inicial creada', '127.0.0.1')
            """,
            (now, username),
        )
        creds_file = config.DATA_DIR / "INITIAL_ADMIN_CREDENTIALS.txt"
        creds_file.write_text(
            f"ThunderHub - Credenciales Iniciales de Administrador\n"
            f"Usuario   : {username}\n"
            f"Contrasena: {plain_pass}\n"
            f"NOTA: Cambia esta contrasena tras el primer inicio de sesion y elimina este archivo.\n",
            encoding="utf-8",
        )
        return username, plain_pass


def log_audit(
    conn: sqlite3.Connection,
    actor_username: str,
    actor_role: str,
    action: str,
    target: str = "",
    details: str = "",
    ip_address: str = "",
) -> None:
    conn.execute(
        """
        INSERT INTO audit_logs (created_at, actor_username, actor_role, action, target, details, ip_address)
        VALUES (?, ?, ?, ?, ?, ?, ?)
        """,
        (int(time.time()), actor_username, actor_role, action, target, details[:500], ip_address[:64]),
    )
