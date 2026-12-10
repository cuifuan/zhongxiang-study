# AI 更新指南（中项学习中心 · 单机版）

> 读者：帮用户升级本机程序的 AI 助手或用户本人。
> 铁律：每次更新都必须由用户当面确认；先备份、再换包、失败自动回滚；**题库不进更新包，也不被替换**。

## 1. 适用范围

只处理「程序 JAR 升级」。题库更新、题库维护是另一件事：题库由维护者自行维护，直接改数据目录里的 `question-bank.db`，不随程序发布。

## 2. 每次更新必须先确认

AI 必须先把以下信息展示给用户，并得到明确同意（如「更新」「可以」「YES」）：

- 当前版本 → 新版本；
- 新 JAR 的完整路径与 SHA-256；
- 本次将备份到哪里；
- 明确声明「题库和个人数据不会被替换」。

用户没有明确同意时，不得执行 `scripts/update.sh`。脚本本身也会要求人工输入 `YES`，不要试图绕过。

## 3. AI 禁止事项

- 禁止跳过备份、禁止跳过确认、禁止代用户输入 YES；
- 禁止 `kill -9`、禁止按进程名批量杀 Java；
- 禁止覆盖 `question-bank.db` 或把它放进更新包；
- 禁止删除 `personal-data.db`、`backups/`、`app/previous/`；
- 禁止 `git reset --hard`、`git clean -fd`、强推覆盖用户改动；
- 禁止把 JAR 替换成未校验的下载文件；
- 禁止在更新失败后手改数据库“试试看”。

## 4. 版本与文件

| 版本 | 来源 | 查询方式 |
|---|---|---|
| 程序版本 | JAR 清单 `Implementation-Version` | `unzip -p app/zhongxiang-java.jar META-INF/MANIFEST.MF` |
| 运行版本 | `/manage/api/system/version` | `curl 127.0.0.1:<端口>/manage/api/system/version` |
| 题库版本 | `question-bank.db` 的 `bank_meta.bank_version` | 同上接口的 `bankVersion` |
| 个人库结构版本 | `personal-data.db` 的 `schema_version` | 同上接口的 `databaseSchemaVersion` |

程序更新只应改变第一个版本号。

## 5. 更新前检查

```bash
# 1. 新包是否为可启动的 Spring Boot JAR
unzip -l /path/to/new.jar | grep 'BOOT-INF/classes/'

# 2. 期望校验和（发布说明里应给出）
shasum -a 256 /path/to/new.jar

# 3. 当前服务是否在跑（在跑也没关系，update.sh 会先停）
cat runtime/backend.port
```

## 6. 更新步骤

```bash
scripts/update.sh /path/to/new.jar [--sha256 <期望值>]
```

脚本按顺序执行：

1. 校验 JAR 结构与可选 SHA-256；
2. 打印当前/新版本，等待人工输入 `YES`；
3. 调用 `backup.sh`：备份两个库、配置、版本信息、校验清单；
4. 停止服务；
5. 旧 JAR 复制到 `app/previous/zhongxiang-java-<旧版本>-<时间>.jar`；
6. 原子替换 `app/zhongxiang-java.jar`；
7. 启动并轮询 `/api/system/version`；
8. 比对运行版本与新包版本。

整个过程中不会写 `question-bank.db`、`personal-data.db`。

## 7. 失败与回滚

以下任一情况视为失败：

- 新 JAR 启动 30 秒内未就绪；
- 运行版本与新包版本不一致；
- 进程启动后立即退出。

脚本会自动：

1. 用 `app/previous/` 里的旧 JAR 覆盖回去；
2. 重启旧版本；
3. 退出码 1，并打印回滚后的地址。

若回滚也失败：停止操作，保留日志（`runtime/backend.log`）与备份，交给用户决定；不得自行删库或重建。

## 8. 数据恢复

只有用户明确要求恢复历史数据时才执行：

```bash
scripts/restore.sh backups/<时间戳>/
```

- 恢复前校验 `SHA256SUMS`；
- 要求人工输入 `YES`；
- 若服务在跑，会先做一次当前备份再停止；
- 题库与个人库成对恢复；
- 恢复前的文件保留为 `*.before-restore-<时间戳>`。

程序版本不随数据恢复改变。

## 9. 验收与记录

| 检查 | 期望 |
|---|---|
| `curl .../api/system/version` | `programVersion` 为新版本 |
| 登录与每日练习 | 正常，无“题库不存在” |
| `question-bank.db` 修改时间 | 更新前后一致（哈希一致） |
| `personal-data.db` | 账号、错题、进度仍在 |
| `backups/<时间戳>/SHA256SUMS` | 校验通过 |
| 失败场景 | 已回滚且旧版本可登录 |

更新完成后在 `docs/STAGE_LOG.md` 或用户自己的记录里写：时间、旧版本→新版本、备份路径、结果。
