# 中项学习中心 · 前端

Vue 3 + Vite + TypeScript + Element Plus。构建产物由 Maven 复制进 Spring Boot 的 `static`，随 JAR 一起发布。

## 开发

```bash
npm install
npm run dev      # http://127.0.0.1:5175，通过 Vite 代理访问后端
npm run build    # vue-tsc 类型检查 + 生产构建，输出 dist/
```

后端开发时默认运行在 `127.0.0.1:8080`，接口前缀 `/manage`；可用 `VITE_API_BASE` 覆盖。登录令牌存在 `sessionStorage` 的 `zhongxiang.token`。

## 页面

| 页面 | 路径 |
|---|---|
| 学习中心（学习计划、练测、错题、词汇、口诀） | `/zhongxiang` |
| 单词题库 | `/zhongxiang/vocabulary` |
| 口诀速练 | `/zhongxiang/mnemonic` |
| 题库管理 | `/admin` |

未匹配路径回到学习中心。

## 目录

```text
src/api/                接口封装
src/modules/quiz/       题库、词汇、口诀、案例等业务模块
src/shared/             主题、通用组件与常量
src/views/              登录页与学习中心外壳
```

模块内的 `constants/study.ts` 定义科目、导航与视图，`data/casePapers.ts` 与 `data/writing.ts` 是案例练习的静态素材。修改这些文件后需要重新 `npm run build`，再打包后端。
