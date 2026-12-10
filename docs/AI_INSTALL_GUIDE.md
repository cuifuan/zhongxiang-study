# AI 安装指南（中项学习中心 · 单机版）

> 读者：帮用户在本机安装本程序的 AI 助手或懂命令行的用户。
> 原则：只装在本机、只监听 127.0.0.1、不碰用户全局环境、不覆盖已有数据。

## 1. 适用范围

本指南只覆盖「第一次安装」与「装完后启动」。已安装过的程序升级见 `AI_UPDATE_GUIDE.md`。

## 2. 先决条件

| 项 | 要求 | 说明 |
|---|---|---|
| Java | 17 或更高（推荐 21 LTS） | 只检测，不自动安装、不修改 `JAVA_HOME` |
| 系统 | macOS / Linux | 脚本为 bash；Windows 需自行把命令翻译成 PowerShell |
| 端口 | 8080 起，最多顺延 50 个 | 只绑定 `127.0.0.1` |
| 磁盘 | ≥ 300 MB | 程序约 45 MB，题库约 1 MB，备份另计 |
| 网络 | 安装本身不需要 | 不要替用户下载来路不明的 JAR |

## 3. 交付物

发布包解压后应包含：

```
zhongxiang-study/
├── app/zhongxiang-java.jar        # 程序（也可在根目录放 zhongxiang-java-*.jar）
├── bank/                          # 题库放置位置；发布包不含 question-bank.db
├── scripts/                       # install/start/stop/backup/update/restore
└── docs/                          # 本指南与更新指南

题库是独立文件，不打进 JAR：更新程序时不会夹带或覆盖它。
```

## 4. AI 的职责边界

允许：

- 读取文件、执行 `scripts/install.sh`、`scripts/start.sh`、`scripts/stop.sh`；
- 检查 Java 版本、端口占用、日志；
- 向用户解释报错并给出下一步命令。

**禁止**：

- 禁止修改 `~/.zshrc`、`~/.bashrc`、系统 `JAVA_HOME` 或全局 PATH；
- 禁止 `sudo`、禁止安装系统级服务；
- 禁止把服务绑定到 `0.0.0.0` 或配置公网访问、反向代理、内网穿透；
- 禁止删除、移动、覆盖用户已有的 `question-bank.db`、`personal-data.db`、`backups/`；
- 禁止把数据库、密钥、日志上传到任何网络位置；
- 禁止跳过备份直接覆盖程序或数据；
- 禁止在用户未明确同意时执行 `git reset --hard`、`git clean -fd` 等破坏性命令。

## 5. 安装前检查

在解压目录执行：

```bash
java -version          # 需要 17+
lsof -nP -iTCP:8080 -sTCP:LISTEN   # 无输出表示 8080 空闲
```

若 `java` 不存在：让用户自行安装 Temurin 17/21（或设置 `ZX_JAVA_HOME` 指向 JDK 目录），不要替用户改全局配置。

## 6. 安装

首次安装必须提供题库：先放到 `bank/question-bank.db`，或用 `--bank` 指定。

```bash
cp /path/to/question-bank.db bank/question-bank.db
scripts/install.sh
```

常用变体：

```bash
scripts/install.sh --jar /path/to/zhongxiang-java-1.0.0.jar --bank /path/to/question-bank.db
scripts/install.sh --no-start          # 只准备文件，不启动
ZX_INSTALL_DIR=/path/to/dir scripts/install.sh --dir /path/to/dir
```

数据目录里没有题库、也没有给出 `--bank` 时，脚本会直接退出，不复制程序。

安装脚本会：

1. 检查 Java 17+；
2. 建立 `app/`、`config/`、`runtime/`、`backups/`；
3. 把 JAR 放到 `app/zhongxiang-java.jar`；
4. 校验题库存在；数据目录里**没有**题库时才放入，已有则保持不动；
5. 生成 `config/secret.env`（登录令牌密钥，权限 600），已存在则复用；
6. 调用 `scripts/start.sh`。

## 7. 首次启动与建号

启动成功后访问 `http://127.0.0.1:8080/manage/`。

- 第一次打开会自动进入建号流程，用户名与密码由用户本人设置；
- 建号接口只在本机、且用户表为空时可用；
- 程序不预置任何账号，也不含任何真实用户数据。

## 8. 数据目录

默认：

| 系统 | 路径 |
|---|---|
| macOS | `~/Library/Application Support/ZhongxiangStudy/` |
| Linux | `${XDG_DATA_HOME:-~/.local/share}/ZhongxiangStudy/` |

可用 `ZX_DATA_DIR` 覆盖。目录内固定两库：

- `question-bank.db`：题库，由维护者自行维护，程序升级不替换；
- `personal-data.db`：个人数据（账号、练习、错题、进度）。

安装目录下的 `backups/` 存备份，`runtime/` 存 PID、端口和日志。

## 9. 端口与访问地址

- 默认 8080；被占用时从 8080 起顺延，写进 `runtime/backend.port`；
- 启动日志会打印实际地址；
- 任何情况下都不应通过路由器端口映射或公网代理暴露本服务。

## 10. 停止与重启

```bash
scripts/stop.sh
scripts/start.sh
```

`stop.sh` 只处理 `runtime/backend.pid` 指向的进程，不会按名字误杀其他 Java 程序。

## 11. 故障排查

| 现象 | 排查 |
|---|---|
| 提示 Java 版本低 | `java -version`；设置 `ZX_JAVA_HOME` 指向 17+ 的 JDK |
| 端口全被占用 | 释放端口，或 `scripts/start.sh --port 18080` |
| 启动后立刻退出 | 看 `runtime/backend.log` 末尾 50 行 |
| 提示题库不存在 | 数据目录缺 `question-bank.db`，用安装参数 `--bank` 放入；不要新建空库 |
| 页面 401 | 未登录或令牌密钥变更，重新登录；不要删个人库 |
| 页面空白 | 确认 JAR 内含 `BOOT-INF/classes/static/index.html`（`unzip -l` 检查） |

## 12. 安全红线

- 不上传 `personal-data.db`、`question-bank.db`、`config/secret.env`、日志；
- 不把 `ZX_JWT_SECRET` 写进笔记、截图或聊天；
- 不把数据目录放进任何同步盘或 Git 仓库；
- 不运行的脚本、不认识的 JAR，一律不执行。

## 13. 安装验收清单

| 检查 | 期望 |
|---|---|
| `scripts/install.sh` | 退出码 0 |
| `runtime/backend.port` | 有端口号 |
| `curl 127.0.0.1:<端口>/manage/api/system/version` | 返回 `programVersion`、`bankVersion` |
| 浏览器打开 `/manage/` | 出现登录/建号页 |
| 建号后进入学习中心 | 题目、词汇、助记词有内容 |
| `scripts/backup.sh` | 生成带 `SHA256SUMS` 的目录 |
| 监听地址 | 只有 `127.0.0.1`，没有 `*` 或 `0.0.0.0` |
