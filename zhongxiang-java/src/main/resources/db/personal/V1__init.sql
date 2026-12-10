-- 个人数据库结构 v1（SQLite）
-- 只放账号、作答记录、错题、复习计划等个人数据；题库内容在 question-bank.db。
-- 题目一律用 uuid 关联，不用题目序号；题库换了编号也不影响历史记录。

CREATE TABLE IF NOT EXISTS schema_version (
    version INTEGER PRIMARY KEY,
    applied_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now'))
);

CREATE TABLE IF NOT EXISTS sys_userinfo (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id TEXT NOT NULL UNIQUE,
    username TEXT NOT NULL COLLATE NOCASE UNIQUE,
    password TEXT NOT NULL,
    avatar_url TEXT,
    phone TEXT,
    created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now')),
    updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now'))
);

CREATE TABLE IF NOT EXISTS sys_file (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    storage_type TEXT NOT NULL DEFAULT 'local',
    bucket TEXT NOT NULL,
    object_key TEXT NOT NULL UNIQUE,
    original_name TEXT,
    content_type TEXT NOT NULL,
    size_bytes INTEGER NOT NULL,
    sha256 TEXT,
    created_by TEXT NOT NULL,
    created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now'))
);

CREATE TABLE IF NOT EXISTS quiz_practice_session (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id TEXT NOT NULL,
    bank_code TEXT NOT NULL,
    mode TEXT NOT NULL,
    title TEXT,
    category TEXT,
    practice_date TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'active',
    cursor INTEGER NOT NULL DEFAULT 0,
    legacy_imported INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now')),
    finished_at TEXT
);

CREATE INDEX IF NOT EXISTS idx_session_user_bank ON quiz_practice_session(user_id, bank_code);

CREATE TABLE IF NOT EXISTS quiz_practice_item (
    session_id INTEGER NOT NULL REFERENCES quiz_practice_session(id) ON DELETE CASCADE,
    question_uuid TEXT NOT NULL,
    position INTEGER NOT NULL,
    correct_option TEXT,
    selected_option TEXT,
    is_correct INTEGER,
    answered_at TEXT,
    PRIMARY KEY (session_id, question_uuid)
);

CREATE TABLE IF NOT EXISTS quiz_user_question (
    user_id TEXT NOT NULL,
    question_uuid TEXT NOT NULL,
    correct_count INTEGER NOT NULL DEFAULT 0,
    wrong_count INTEGER NOT NULL DEFAULT 0,
    wrong_active INTEGER NOT NULL DEFAULT 0,
    last_wrong_option TEXT,
    last_wrong_date TEXT,
    legacy_imported_at TEXT,
    updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now')),
    PRIMARY KEY (user_id, question_uuid)
);

CREATE INDEX IF NOT EXISTS idx_user_question_wrong
    ON quiz_user_question(user_id, wrong_active, wrong_count);

CREATE TABLE IF NOT EXISTS quiz_word_attempt (
    id TEXT PRIMARY KEY,
    owner_id TEXT NOT NULL,
    bank_code TEXT NOT NULL,
    word_uuid TEXT NOT NULL,
    direction TEXT NOT NULL,
    english TEXT,
    meaning TEXT,
    category TEXT,
    options TEXT NOT NULL,
    correct_option TEXT NOT NULL,
    selected_option TEXT,
    cancelled INTEGER NOT NULL DEFAULT 0,
    served_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now')),
    answered_at TEXT,
    next_review_at TEXT,
    result_stage INTEGER
);

CREATE INDEX IF NOT EXISTS idx_word_attempt_open
    ON quiz_word_attempt(owner_id, bank_code, direction, selected_option);

CREATE TABLE IF NOT EXISTS quiz_word_progress (
    owner_id TEXT NOT NULL,
    word_uuid TEXT NOT NULL,
    direction TEXT NOT NULL,
    stage INTEGER NOT NULL DEFAULT 0,
    next_review_at TEXT,
    last_review_at TEXT,
    correct_count INTEGER NOT NULL DEFAULT 0,
    wrong_count INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (owner_id, word_uuid, direction)
);

CREATE TABLE IF NOT EXISTS quiz_mnemonic_progress (
    user_id TEXT NOT NULL,
    mnemonic_uuid TEXT NOT NULL,
    status TEXT NOT NULL,
    wrong_count INTEGER NOT NULL DEFAULT 0,
    review_count INTEGER NOT NULL DEFAULT 0,
    last_rated_at TEXT,
    next_review_at TEXT,
    updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now')),
    PRIMARY KEY (user_id, mnemonic_uuid)
);

CREATE TABLE IF NOT EXISTS quiz_review_task (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id TEXT NOT NULL,
    bank_code TEXT,
    question_uuid TEXT,
    title TEXT NOT NULL,
    category TEXT,
    subcategory TEXT,
    criterion TEXT,
    context TEXT,
    status TEXT NOT NULL DEFAULT 'pending',
    last_verdict TEXT,
    cross_day INTEGER NOT NULL DEFAULT 0,
    review_count INTEGER NOT NULL DEFAULT 0,
    due_date TEXT,
    next_review_at TEXT,
    last_attempt_at TEXT,
    source_ref TEXT,
    created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now')),
    updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now'))
);

CREATE INDEX IF NOT EXISTS idx_review_task_due
    ON quiz_review_task(user_id, status, due_date);

CREATE TABLE IF NOT EXISTS quiz_review_attempt (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    task_id INTEGER NOT NULL,
    user_id TEXT NOT NULL,
    verdict TEXT NOT NULL,
    cross_day INTEGER NOT NULL DEFAULT 0,
    context TEXT,
    answer TEXT,
    criterion TEXT,
    note TEXT,
    next_start TEXT,
    attempted_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now'))
);

CREATE INDEX IF NOT EXISTS idx_review_attempt_task ON quiz_review_attempt(task_id);

CREATE TABLE IF NOT EXISTS case_answer (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id TEXT NOT NULL,
    question_uuid TEXT NOT NULL,
    answer_text TEXT,
    score INTEGER,
    checked_points TEXT,
    practice_date TEXT NOT NULL,
    client_date TEXT,
    answered_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now')),
    created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now')),
    UNIQUE (user_id, question_uuid, practice_date)
);

CREATE INDEX IF NOT EXISTS idx_case_answer_day ON case_answer(user_id, practice_date);
