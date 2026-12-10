# zhongxiang-study · 中项学习中心

2026-11-26 从原高项学习项目复制改造（该项目已于 2026-12-09 移入废纸篓），承载软考中项（系统集成项目管理工程师）的选择题学习与练测。教材按第 3 版口径，领域分组取自 `09-软考中项/错题追踪/question-bank.json` 的 level1 字段。工程规范沿用 [AGENTS-工程](../AGENTS-工程.md)。

## 入口

| 页面 | 路径 | 说明 |
|---|---|---|
| 中项学习中心 | `/zhongxiang` | 选择题（随手刷／章练／节练／章测／模块测／模测）、应用技术案例练习、学习报告、练测记录、错题本、AI 对话同步学习。侧边栏四组：科目练习（含助记词训练入口）／学习进度／章节学习／题库与工具 |
| 助记词训练 | `/zhongxiang/mnemonic` | 速记 100 条卡片训练：新学／5-3-1／正向／反向／乱序／错题重测／全量；出题后先在「助记词」「内容」两个填空里凭记忆作答，点显示答案再看「我的作答 vs 标准答案」对比，自评后按 1、3、7、14、30 天排复习 |
| 题库管理 | `/admin` | 本人题库与选择题维护 |

未匹配路径回学习中心。

## 启动

```bash
npm install
npm run dev      # http://127.0.0.1:5175，strictPort
npm run build    # vue-tsc 类型检查 + 生产构建
```

后端不随本项目：沿用 x-boot（默认 127.0.0.1:9812），vite 把 `/manage` 代理过去；`VITE_API_BASE` 可覆盖接口前缀。登录令牌存 sessionStorage（键 `lifeos.xboot.token`）。

## 与高项项目的差异

| 项 | 高项 gaoxiang-study | 中项 zhongxiang-study |
|---|---|---|
| 端口 | 5174 | 5175 |
| 学习中心路径 | `/gaoxiang` | `/zhongxiang` |
| 接口前缀 | `/api/quiz/gaoxiang` | `/api/quiz/zhongxiang` |
| 题库代码 | `ruankao-gaoxiang`（800 题） | `ruankao-zhongxiang`（394 题） |
| 教材版本 | 第 4 版 | 第 3 版 |
| 领域分组 | 技术／项目管理上／项目管理下／高级项目管理／标准规范及其他 | 技术／项目管理上／项目管理下／标准规范及其他（无绩效域组） |
| 科目 | 综合知识、案例分析、论文 | 基础知识、应用技术（论文入口已去掉） |
| 单词题库 | 有 | 入口已去掉（题库管理里的单词能力保留） |

中项的「应用技术」有两种练法：一是「真题整卷」，按机考界面排版：顶部作答进度与卷面须知；左栏按「必答题／选答 2 题」分组，试题下挂 01／02／03 小题并用圆点标出未答／已答／标记／当前；右侧上方是材料区（放大、缩小、强调显示），下方左小题题干、右富文本作答框（加粗等格式、上下标、行距、撤销、重置、字数），底栏有上一题／下一题、特殊符号、标记、计算器（shunting-yard 求值，不走 eval）。作答草稿按账号存 `localStorage`，可一键复制整卷或单题给 AI 批改。二是原有的「小题直答」：题干＋作答框＋解析与采分点，批改靠一键复制发给 AI（`GaoxiangWriting.vue` 的 `copyCase` 拼好题干、作答、采分点和判分要求）。整卷数据在 `src/modules/quiz/data/casePapers.ts`，组件为 `CasePaperPractice.vue`。

后端侧：`QuizMapper.bankIdByCode`、`QuizService` 的 `bank(code)`／`textbook(code)`／`modules(code)` 与 `ZhongxiangQuizController` 提供 `/api/quiz/zhongxiang`；高项原有 `/api/quiz/gaoxiang` 路径与行为未改。

助记词接口单独一个 `QuizMnemonicController`，路径 `/api/quiz/zhongxiang/mnemonics`，复用 `quiz:practice` 权限：

| 方法 | 路径 | 作用 |
|---|---|---|
| GET | `/api/quiz/zhongxiang/mnemonics` | 取 100 条并合并当前账号进度 |
| POST | `/{id}/rate` | 提交自评 `known`／`fuzzy`／`unknown`，返回更新后的条目 |
| POST | `/{id}/answer` | 改写标准答案（助记＋要点）；全局 PUT 被 Sa-Token 拦截，故走 POST |
| POST | `/reset` | 清空本人进度，返回删除行数 |

数据在 `quiz_mnemonic`（条目，`terms` 存 JSON 数组）与 `quiz_mnemonic_progress`（账号进度，主键 user_id＋mnemonic_id），迁移脚本 `x-boot/sql/postgresql/021-mnemonic-trainer.sql`。

主题三档：`shared/composables/useTheme.ts` 管理 `light`／`dark`／`sepia`，写 `html.dark` 与 `html[data-theme='sepia']`，选择存 `localStorage` 的 `lifeos.ui.theme`；登录页用 `ThemeToggle`（单击循环），学习中心页头用 `ThemeSwitch`（三键直选）。配色变量分布在 `shared/styles/theme.css`、`assets/styles/quiz.css`、模块内 `gaoxiangStudy.css`／`mnemonic.css`。

## 结构

- `src/modules/quiz/`：全部学习业务（views/components/api/types/composables/utils/constants/styles/data）。
- `src/modules/quiz/views/MnemonicTrainView.vue`：助记词训练页，挂成 `/zhongxiang/mnemonic` 子路由、走 QuizView 的 RouterView 分支，左侧导航保持可见；状态与请求在 `composables/useMnemonicTrainer.ts`，卡片、模式面板、错题本各一个组件。
- `src/modules/quiz/constants/mnemonic.ts`：训练模式、A—E 分组（按原题号每 20 条）、状态文案集中在这里。
- `src/views/QuizView.vue`：学习中心主页面；左侧菜单为扁平导航，含「题库与工具」分组。
- `src/modules/quiz/constants/gaoxiang.ts`：领域分组与科目表，中项口径在这里改。
- `src/modules/quiz/constants/banks.ts`：`GAOXIANG_BANK_CODE` 常量名沿用，值已改为 `ruankao-zhongxiang`。

## 已知遗留

- 组件与常量文件名仍保留 `Gaoxiang*` 前缀（如 `GaoxiangStudyHome.vue`、`constants/gaoxiang.ts`），改名会牵动大量 import，本次先不改；对外文案已全部换为中项。
- 中项题库 4 道题（Q103、Q230、Q232、Q242）原卷带图，本次只导文本，图未迁移。
