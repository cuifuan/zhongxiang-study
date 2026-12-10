/** 自评结果，与后端 MnemonicConstants 的状态取值一致。 */
export type MnemonicStatus = 'known' | 'fuzzy' | 'unknown'

/**
 * 训练模式。daily 是默认入口：按「到期 → 高频未学 → 错得多」组 10 条；
 * forward 看考点想答案，reverse 看要点想考点与助记。
 */
export type MnemonicMode = 'daily' | 'new' | 'fiveThreeOne' | 'forward' | 'reverse' | 'shuffle' | 'wrong' | 'all'

/** 卡片的三拍：读口诀、默写、逐点核对。 */
export type MnemonicPhase = 'cue' | 'recall' | 'check'

/** 5-3-1 模式的三个阶段：浏览、自测、错题重测。 */
export type MnemonicStage = 'browse' | 'test' | 'retest'

/** 单条助记词与当前账号进度的合并数据。 */
export interface MnemonicItem {
  id: number
  seq: number
  category: string
  keyword: string
  mnemonic: string | null
  terms: string[]
  pitfalls: string | null
  examWeight: number
  status: MnemonicStatus | null
  wrongCount: number
  reviewCount: number
  lastRatedAt: string | null
  nextReviewAt: string | null
}

/** 一轮训练的统计结果。 */
export interface MnemonicRound {
  known: number
  fuzzy: number
  unknown: number
}

/** 改写标准答案时提交的内容：助记与要点。 */
export interface MnemonicAnswerDraft {
  mnemonic: string
  terms: string[]
}
