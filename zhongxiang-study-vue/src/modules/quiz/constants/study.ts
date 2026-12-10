import type { QuizMode } from '@/api/quiz'

export const QUICK_PRACTICE_MODE = 'quick'
export const STUDY_TEST_MODES: ReadonlySet<QuizMode> = new Set(['chapter_test', 'module_test', 'mock'])
export const STUDY_PASS_PERCENT = 65
export const STUDY_SECTION_SEPARATOR = '｜'
export const STUDY_DAILY_GOAL = 20
/**
 * 每日三条计划的达标线：新题／薄弱章 10 题、错题复测 10 题、案例小题 1 道。
 * 学习计划的今日任务与任务记录页共用这一份口径，别在组件里另写数字。
 */
export const STUDY_PLAN_TARGETS = { fresh: 10, review: 10, case: 1 } as const
export const STUDY_GROUPS = [
  { name: '技术', chapters: ['IT基础/信息化'] },
  { name: '项目管理上', chapters: ['项目管理基础', '整体管理', '范围管理', '时间管理', '成本管理', '质量管理'] },
  { name: '项目管理下', chapters: ['人力资源管理', '沟通管理', '风险管理', '采购管理', '干系人管理'] },
  { name: '标准规范及其他', chapters: ['法律法规与标准', '专业英语', '未分类'] },
] as const

/**
 * 中项只有两个科目：基础知识（75 道单选）与应用技术（案例分析）。
 * 论文不考，入口已去掉；'essay' 仅留在类型里兼容旧写作组件的分支。
 * 2026-12-10 富安要求侧栏改成口语化的「练习一下」三项：
 * 选择题 / 案例题 / 口诀速练，label 同时用作页面 h1，所以这里只留 label。
 */
export const STUDY_SUBJECTS = [
  { key: QUICK_PRACTICE_MODE, label: '选择题' },
  { key: 'case', label: '案例题' },
] as const

export const STUDY_NAVIGATION = [
  { title: '学习进度', items: [{ key: 'report', label: '学习计划' }, { key: 'history', label: '任务记录' }, { key: 'wrong', label: '错题本' }] },
  { title: '章节学习', items: [{ key: 'daily', label: '每日 20 题' }, { key: 'domain', label: '章节练习' }] },
] as const

/**
 * 侧边栏已去掉「测试」分组（2026-12-01 富安要求），但章节测试的视图
 * 仍被课程大纲里的入口复用，所以 'tests' 继续留在类型里。
 * 应用技术一侧的「案例章测／案例模拟测试」及配套自评页已整体移除，
 * 改为「小题作答 + 解析 + 一键复制给 AI 打分」。
 * 2026-12-10 富安要求：整卷模块下线（'paper' 随之从导航与视图移除），
 * 案例练习与计算题专项合并成一张列表。
 * 2026-12-10 再次调整：课程大纲（'outline'）从侧栏撤掉，位置给每日 20 题；
 * 每日 20 题原先挂在章节练习页顶部的入口卡也一并删除，避免同一功能两个入口。
 */
export type StudyView = typeof STUDY_NAVIGATION[number]['items'][number]['key']
  | typeof STUDY_SUBJECTS[number]['key']
  | 'daily' | 'essay'
  | 'tests'
  // 错题重练：不在侧栏出现，只由学习计划的「复习错题」进入，与每日 20 题共用答题舞台。
  | 'wronground'

/**
 * 已从侧边栏移除、但视图仍在的入口标题。
 * 课程大纲里的「测试」「前往章测」按钮仍会跳到章节测试视图，页面 h1 从这里取；
 * 否则脱离了 STUDY_NAVIGATION 的 label 查找，标题会是空的。
 */
export const HIDDEN_VIEW_LABELS: Partial<Record<StudyView, string>> = {
  tests: '章节测试',
}
