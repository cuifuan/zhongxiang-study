-- 题库数据库结构 v1（SQLite）
-- 只放官方题库内容；个人作答、错题、进度一律在 personal-data.db。
-- 题目、单词、助记词、案例小题都用 uuid 做稳定标识，序号只用于展示排序。

PRAGMA user_version = 1;

CREATE TABLE bank_meta (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);

CREATE TABLE quiz_bank (
    id INTEGER PRIMARY KEY,
    code TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL,
    description TEXT,
    bank_type TEXT NOT NULL DEFAULT 'choice',
    owner_id TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'active',
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TEXT,
    updated_at TEXT
);

CREATE TABLE quiz_question (
    id INTEGER PRIMARY KEY,
    uuid TEXT NOT NULL UNIQUE,
    bank_id INTEGER NOT NULL,
    code TEXT NOT NULL,
    question_type TEXT NOT NULL DEFAULT 'choice',
    stem TEXT NOT NULL,
    explanation TEXT,
    difficulty TEXT,
    category TEXT,
    subcategory TEXT,
    knowledge_area TEXT,
    paper_name TEXT,
    original_number TEXT,
    source_ref TEXT,
    textbook_edition INTEGER,
    tags TEXT,
    status TEXT NOT NULL DEFAULT 'active',
    created_at TEXT,
    updated_at TEXT,
    UNIQUE (bank_id, code)
);

CREATE INDEX idx_question_bank_status ON quiz_question(bank_id, status);

CREATE TABLE quiz_question_option (
    question_id INTEGER NOT NULL,
    option_key TEXT NOT NULL,
    content TEXT NOT NULL,
    is_correct INTEGER NOT NULL DEFAULT 0,
    analysis TEXT,
    sort_order INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (question_id, option_key)
);

CREATE TABLE quiz_question_figure (
    question_id INTEGER NOT NULL,
    file_key TEXT NOT NULL,
    sha256 TEXT,
    content_type TEXT,
    caption TEXT,
    sort_order INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (question_id, file_key)
);

CREATE TABLE quiz_word (
    id INTEGER PRIMARY KEY,
    uuid TEXT NOT NULL UNIQUE,
    bank_id INTEGER NOT NULL,
    english TEXT NOT NULL,
    meaning TEXT NOT NULL,
    category TEXT,
    explanation TEXT,
    enabled INTEGER NOT NULL DEFAULT 1,
    updated_at TEXT,
    UNIQUE (bank_id, english)
);

CREATE INDEX idx_word_bank ON quiz_word(bank_id, enabled);

CREATE TABLE quiz_mnemonic (
    id INTEGER PRIMARY KEY,
    uuid TEXT NOT NULL UNIQUE,
    bank_code TEXT NOT NULL,
    seq INTEGER NOT NULL,
    category TEXT,
    keyword TEXT,
    mnemonic TEXT,
    terms TEXT,
    pitfalls TEXT,
    exam_weight INTEGER,
    status TEXT NOT NULL DEFAULT 'active',
    source_ref TEXT,
    created_at TEXT,
    updated_at TEXT,
    UNIQUE (bank_code, seq)
);

CREATE TABLE case_paper (
    id INTEGER PRIMARY KEY,
    code TEXT NOT NULL UNIQUE,
    title TEXT,
    kind TEXT,
    source_ref TEXT,
    notice TEXT,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TEXT,
    updated_at TEXT
);

CREATE TABLE case_section (
    id INTEGER PRIMARY KEY,
    paper_id INTEGER NOT NULL,
    code TEXT NOT NULL,
    label TEXT,
    title TEXT,
    ordinal TEXT,
    score INTEGER,
    material TEXT,
    tables TEXT,
    pick_count INTEGER,
    task_question TEXT,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TEXT,
    updated_at TEXT,
    UNIQUE (paper_id, code)
);

CREATE TABLE case_question (
    id INTEGER PRIMARY KEY,
    uuid TEXT NOT NULL UNIQUE,
    section_id INTEGER NOT NULL,
    code TEXT NOT NULL,
    label TEXT,
    stem TEXT NOT NULL,
    answer TEXT,
    tips TEXT,
    drill_keywords TEXT,
    score INTEGER,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TEXT,
    updated_at TEXT,
    UNIQUE (section_id, code)
);
