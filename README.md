# 中项学习中心

软考中项（系统集成项目管理工程师）的本地刷题系统。后端 Spring Boot，前端 Vue 3，数据存放在两个 SQLite 文件里，只监听 `127.0.0.1`，不联网、不上传。

适合一个人在自己的电脑上练习：选择题、每日 20 题、错题重练、英语词汇、口诀速练、案例题和学习统计。首次启动在浏览器里创建本机账号，之后用这个账号登录。

![学习计划页：今日目标、刷题进度与近 7 天趋势](docs/assets/study-plan.jpg)

*学习计划页：今日目标（新题／错题复测／案例小题）、连刷进度与近 7 天趋势，数据全部来自本机 SQLite*

## 目录

- [功能](#功能)
- [环境要求](#环境要求)
- [题库不随程序发布](#题库不随程序发布)
- [快速开始](#快速开始)
- [数据目录](#数据目录)
- [更新与回滚](#更新与回滚)
- [从源码构建](#从源码构建)
- [安全与隐私](#安全与隐私)
- [目录结构](#目录结构)
- [文档](#文档)
- [许可证](#许可证)

## 功能

| 模块 | 说明 |
|---|---|
| 学习计划 | 按章节看进度、正确率和每日题量 |
| 每日练测 | 10 道错题复测 + 10 道新题，按上海时区计算“今天” |
| 随手刷 | 按科目顺序连续作答，答完即存 |
| 错题本 | 记录错误次数与最近错项，可整轮重练 |
| 词汇与口诀 | 中英互译、口诀填空，进度分别保存 |
| 案例题 | 小题直答与句式跟打两种作答方式，可复制作答交给 AI 批改 |
| 题库管理 | 查看题库、题目和题图，维护解析 |

## 环境要求

- Java 17 或更高版本（Temurin、Zulu、Oracle JDK 均可）
- macOS 或 Linux；脚本依赖 `bash`、`curl`、`unzip`、`python3`
- 浏览器：Chrome、Edge、Safari、Firefox 的较新版本

脚本不会安装 Java，也不会修改全局 `JAVA_HOME`。Windows 可以直接运行 JAR，但安装脚本未做 Windows 适配。

## 题库不随程序发布

本仓库和发布包都不含 `question-bank.db`。题库是独立文件，需要你自己准备，原因有两个：

1. 题目、解析和案例的内容权利不属于代码许可证；
2. 程序更新只替换 JAR，不能夹带或覆盖你的题库。

首次安装时把题库放到发布包的 `bank/question-bank.db`，或者用 `--bank` 指定路径。数据目录里已有题库时，安装脚本只检测、不覆盖。

## 快速开始

从 Releases 下载 `zhongxiang-study-<版本>.zip`，解压后进入目录：

```bash
# 1. 放入题库（若已在 bank/question-bank.db 可跳过）
cp /path/to/question-bank.db bank/question-bank.db

# 2. 安装并启动，浏览器会自动打开
scripts/install.sh
```

也可以显式指定题库和程序：

```bash
scripts/install.sh --bank /path/to/question-bank.db --jar app/zhongxiang-java.jar
```

首次打开会进入“创建账号”页，用户名 2–32 位、密码 8–20 位。账号只保存在本机，忘记密码无法找回。

常用命令：

```bash
scripts/start.sh          # 启动；端口被占用时从 8080 起顺延
scripts/stop.sh           # 停止
scripts/backup.sh         # 备份程序状态与数据
scripts/restore.sh <备份目录>
scripts/update.sh <新JAR> [--sha256 <期望值>]
```

## 数据目录

程序目录和数据目录分开，删掉程序不会影响成绩。

| 系统 | 默认数据目录 |
|---|---|
| macOS | `~/Library/Application Support/ZhongxiangStudy` |
| Linux | `${XDG_DATA_HOME:-~/.local/share}/ZhongxiangStudy` |
| Windows | `%APPDATA%\ZhongxiangStudy` |

可用环境变量 `ZX_DATA_DIR` 覆盖。目录内主要有：

- `personal-data.db`：账号、练测记录、错题、词汇与口诀进度。**永远不要用旧文件覆盖它。**
- `question-bank.db`：题库，可整体替换。
- `files/`：题图等本地文件。
- `backups/`：备份脚本生成的快照。

## 更新与回滚

`update.sh` 会先展示新旧版本、JAR 的 SHA-256 和备份位置，要求人工输入 `YES` 才继续。流程是：备份 → 停服 → 换 JAR → 启动并核对版本；任何一步失败都会自动恢复旧程序。它不会修改 `question-bank.db` 和 `personal-data.db`。

更新程序前建议先执行 `scripts/backup.sh`；需要还原数据时先停服，再用 `scripts/restore.sh`。

## 从源码构建

```bash
# 前端
cd zhongxiang-study-vue
npm install
npm run build

# 后端（会把 dist 打进 JAR，但不含题库）
cd ../zhongxiang-java
mvn clean package

# 安装到独立目录
cd ..
scripts/install.sh --jar zhongxiang-java/target/zhongxiang-java-1.0.0.jar \
  --bank /path/to/question-bank.db --dir /path/to/install
```

仅构建后端时需要先构建前端，否则 JAR 里没有页面。开发模式下前端执行 `npm run dev`，通过 Vite 代理访问 `127.0.0.1:8080`。

## 安全与隐私

- 服务只绑定 `127.0.0.1`，不监听局域网地址。
- 没有遥测、统计上报或云端同步；题库和个人数据不会离开本机。
- 登录令牌密钥由安装脚本随机生成，保存在安装目录的 `config/secret.env`（权限 600）。
- 口令使用固定盐 + 三轮 MD5 摘要，仅用于本机单用户场景，不应当作互联网服务的密码方案复用。
- 备份目录含个人数据，请勿上传到公开仓库或网盘。

## 目录结构

```text
zhongxiang-java/         Spring Boot 后端与 SQLite 初始化脚本
zhongxiang-study-vue/    Vue 3 前端
scripts/                 安装、启动、停止、备份、恢复、更新
docs/                    安装、更新与数据结构说明
app/                     安装后的 JAR（运行时生成）
bank/                    题库放置位置（不入库）
```

## 文档

- [安装指南](docs/AI_INSTALL_GUIDE.md)
- [更新与回滚指南](docs/AI_UPDATE_GUIDE.md)
- [数据结构](docs/DATA_SCHEMA.md)

## 许可证

源代码采用 [PolyForm Noncommercial License 1.0.0](LICENSE)，仅限非商业用途。题库内容不在该许可证范围内，详见 [NOTICE](NOTICE)。

本项目与工业和信息化部、中国计算机技术职业资格网、软考办及任何考试培训机构无隶属或合作关系。
