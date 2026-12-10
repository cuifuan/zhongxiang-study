# 数据存储设计

> 版本：1（2026-12-10，阶段 3 落地）｜适用：`zhongxiang-java`

## 1. 两个文件，职责分开

单机版运行时数据目录（macOS 默认 `~/Library/Application Support/ZhongxiangStudy/`，可用环境变量 `ZX_DATA_DIR` 覆盖）：

| 文件 | 内容 | 谁来写 | 更新方式 |
|---|---|---|---|
| `question-bank.db` | 官方题库：题库、题目、选项、图片引用、词汇、助记词、案例卷/大题/小题、题库版本 | 只读（独立文件，首次安装时由 `scripts/install.sh --bank` 放入） | 整文件替换，停止服务后操作 |
| `personal-data.db` | 用户、错题与收藏、答题历史、练习会话、词汇/助记词/复测进度、案例作答、文件元数据、结构版本 | 程序运行期写入 | 增量迁移（`schema_version`） |

- 两个文件必须成对存在；`question-bank.db` 缺失或版本读不出时启动直接报错，不静默重建。
- 备份目录：`backups/`；用户上传/安装的图片：`files/`。
- 个人数据文件禁止提交到任何仓库（`.gitignore` 已排除运行目录，仍以打包脚本二次校验为准）。

## 2. 连接方式：ATTACH

程序只连 `personal-data.db` 作为主库，再把它作为 schema 名 `bank` 挂上来：

```sql
ATTACH DATABASE '/…/question-bank.db' AS bank
```

由 `DataSourceConfig` 写入 Hikari 的 `connectionInitSql`，每个连接自动执行。

好处：不限定 schema 的 SQL 里 `quiz_question`、`quiz_bank` 等名字会自动在主库与 `bank` 之间解析，跨库 JOIN 保持原写法；个人表写入仍在主库事务里。

代价：两库不能共用一个事务。题库更新时采取「替换文件 → 校验 → 失败回滚」，而不是跨库事务。

## 3. 标识：UUID 是唯一稳定键

自增序号只在本文件内有意义，跨题库版本会变，因此个人表只存：

- `bank_code`：题库代码，如 `ruankao-zhongxiang`、`zhongxiang-vocabulary`；
- `question_uuid` / `word_uuid` / `mnemonic_uuid`：内容行的稳定 UUID。

服务层与 HTTP 协议仍用整数 `id`：查询时 `JOIN … ON q.uuid = 个人表.xxx_uuid` 并 `SELECT q.id`；写入时 `(SELECT uuid FROM quiz_question WHERE id = ?)`。调用方无需改字段。

UUID 生成规则（维护脚本 `scripts/build_bank_db.py`）：

| 对象 | 名称 | 说明 |
|---|---|---|
| 题目 | `question:<bank_code>:<code>` | UUIDv5，RFC 4122 URL 命名空间 |
| 词汇 | `word:<bank_code>:<english>:<meaning>` | 同一英文不同释义视为不同词条 |
| 助记词 | `mnemonic:<bank_code>:<seq>` | |
| 案例小题 | `case:<paper_code>:<section_code>:<q_code>` | |

应用内新建题目用随机 UUID（`UUID.randomUUID()`），格式相同。

## 4. 时间：固定宽度 UTC 文本

SQLite 没有原生时间类型，全部按文本存：

- 时刻：`yyyy-MM-dd'T'HH:mm:ss'Z'`（UTC）。SQL 用 `strftime('%Y-%m-%dT%H:%M:%SZ','now')`，Java 用 `IsoTime.now()/utc()`。固定宽度保证字符串比较就是时间比较。
- 业务日期：`yyyy-MM-dd`（上海时区）。SQL 用 `date(now,'+8 hours')` / `date(列,'+8 hours')` 换算。
- 禁止混入 `CURRENT_TIMESTAMP`（输出带空格、无 Z，排序会错）。

读取时 sqlite-jdbc 不支持 `getObject(col, OffsetDateTime.class)`，因此实体里所有读回的时刻字段一律是 `String`；需要计算时再 `IsoTime.parse()`。

## 5. 表清单

`question-bank.db`（`db/bank/schema.sql`，`PRAGMA user_version = 1`）：

`bank_meta`、`quiz_bank`、`quiz_question`、`quiz_question_option`、`quiz_question_figure`、`quiz_word`、`quiz_mnemonic`、`case_paper`、`case_section`、`case_question`。

`personal-data.db`（`db/personal/V1__init.sql`）：

`schema_version`、`sys_userinfo`、`sys_file`、`quiz_practice_session`、`quiz_practice_item`、`quiz_user_question`、`quiz_word_attempt`、`quiz_word_progress`、`quiz_mnemonic_progress`、`quiz_review_task`、`quiz_review_attempt`、`case_answer`。

图片在题库里只存 `file_key`（如 `bank/figures/Q164.png`）+ SHA-256；首次启动由 `DatabaseBootstrap` 复制进本地存储并补一条 `sys_file` 记录，前端仍按 `fileId` 取图。

## 6. 迁移规则

个人库：

1. 启动时读 `schema_version.max(version)`；没有表则视为 0。
2. 文件版本 > 程序期望版本 → 拒绝启动（提示升级程序），绝不降级写库。
3. 否则按顺序执行 `db/personal/V<n>__*.sql`，每个文件一个事务，成功后登记版本。
4. 迁移前是否备份由启动脚本负责（阶段 5）；程序内不做隐式备份或删库。

题库：

- 版本读 `bank.bank_meta.bank_version`，启动日志打印；结构版本读 `bank` 文件头的 `PRAGMA user_version`。
- 更新流程（阶段 5 实现）：下载 → SHA-256 → 差异说明 → 用户确认 → 备份两库 → 替换 → 校验 → 失败回滚。

## 7. 题库归属：自行维护（2026-12-10 确认）

题库文件由维护者本人用 AI 辅助维护，新增题目、修改解析/分类都直接写 `question-bank.db`，不再拆进个人库。

由此带来的硬约束：

- **程序更新不携带、不覆盖题库。** 发布程序时不能把新的 `question-bank.db` 打进更新包，也不能在启动/升级时替换已有题库文件；已有题库只由维护者手动或 AI 会话更新。
- 题库更新前先备份（程序库 + 个人库成对），更新后跑 `scripts/build_bank_db.py` 的校验项。
- 用户（其他人）拿到的是同一份随包题库；若他们自行补题，同样留在本地文件里，程序升级不得动它。
- 因此题库更新是独立动作，不要求「下载→SHA-256→差异说明→确认」自动流程；若将来开放远程题库，再按该流程补。
