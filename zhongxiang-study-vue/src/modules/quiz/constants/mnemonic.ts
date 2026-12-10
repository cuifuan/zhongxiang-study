import type { MnemonicMode, MnemonicStage, MnemonicStatus } from '@/modules/quiz/types/mnemonic'
import { GAOXIANG_STUDY_PATH } from '@/modules/quiz/constants/routes'

/** 助记词训练页路由：学习中心的子路由，跟着 GAOXIANG_STUDY_PATH 走。 */
export const MNEMONIC_PATH = `${GAOXIANG_STUDY_PATH}/mnemonic`

/** 每组条数，与 5-3-1 模式的组容量一致。 */
export const MNEMONIC_GROUP_SIZE = 20

/** 一轮「今日训练」的条数：与每日 20 题同一档，做完能停。 */
export const MNEMONIC_DAILY_SIZE = 10

/** 今日已练条数记在本地，跨刷新不清零，隔天自动作废。 */
export const MNEMONIC_DAILY_STORAGE_KEY = 'zhongxiang-mnemonic-daily-v1'

/** 命中率达到此线判「会」，低于下一条线判「不会」，中间是「模糊」。 */
export const MNEMONIC_HIT_KNOWN = 0.8
export const MNEMONIC_HIT_FUZZY = 0.4

/** 间隔复习与错误判定用到的状态名，集中在此避免页面散写字符串。 */
export const MNEMONIC_STATUS_LABELS: Record<MnemonicStatus, string> = {
  known: '会',
  fuzzy: '模糊',
  unknown: '不会',
}

/** 一个训练模式在页面上的显示文案。 */
export interface MnemonicModeOption {
  key: MnemonicMode
  label: string
  hint: string
}

/** 自选练习里的模式；今日训练（daily）是首页入口，不混进这个网格。 */
export const MNEMONIC_MODES: MnemonicModeOption[] = [
  { key: 'new', label: '新学', hint: '只抽还没评过的条目' },
  { key: 'fiveThreeOne', label: '5-3-1', hint: '浏览 → 自测 → 只重测错的' },
  { key: 'forward', label: '正向测试', hint: '看考点，默写答案要点' },
  { key: 'reverse', label: '反向测试', hint: '看答案要点，默写考点' },
  { key: 'shuffle', label: '乱序测试', hint: '打乱顺序，防止靠位置记忆' },
  { key: 'wrong', label: '错题重测', hint: '只抽标为模糊和不会的' },
  { key: 'all', label: '全量测试', hint: '所选分组内全部条目' },
]

/** 分组按原题号切段，A—E 各 20 条。 */
export interface MnemonicGroup {
  key: string
  label: string
  from: number
  to: number
}

export const MNEMONIC_GROUPS: MnemonicGroup[] = [
  { key: 'all', label: '全部 1—100', from: 1, to: 100 },
  { key: 'A', label: 'A 组 1—20', from: 1, to: 20 },
  { key: 'B', label: 'B 组 21—40', from: 21, to: 40 },
  { key: 'C', label: 'C 组 41—60', from: 41, to: 60 },
  { key: 'D', label: 'D 组 61—80', from: 61, to: 80 },
  { key: 'E', label: 'E 组 81—100', from: 81, to: 100 },
]

/** 5-3-1 三个阶段的标题。 */
export const MNEMONIC_STAGE_LABELS: Record<MnemonicStage, string> = {
  browse: '第 1 步 · 浏览',
  test: '第 2 步 · 自测',
  retest: '第 3 步 · 错题重测',
}
