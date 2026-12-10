import { MNEMONIC_HIT_FUZZY, MNEMONIC_HIT_KNOWN } from '@/modules/quiz/constants/mnemonic'
import type { MnemonicItem, MnemonicStatus } from '@/modules/quiz/types/mnemonic'

/** 去掉空白与常见标点，只留可比较的字。 */
export function normalizeAnswer(text: string): string {
  return text
    .toLowerCase()
    .replace(/[\s\u3000]/g, '')
    .replace(/[，。、；：！？,.;:!?'"“”‘’（）()【】\[\]{}<>《》\-—_/\\|·~`]/g, '')
}

/**
 * 一条要点是否写出来了。
 *
 * 先看整条是否原样出现；没出现再按字符覆盖率算，照顾「高层级需求」写成「高层需求」这种
 * 记住意思但没记全的情况。宁可判宽一点：核对阶段他能点一下改回未命中。
 */
export function termHit(answer: string, term: string): boolean {
  const mine = normalizeAnswer(answer)
  if (mine.length === 0) {
    return false
  }
  const target = normalizeAnswer(term)
  if (target.length === 0) {
    return false
  }
  if (mine.includes(target)) {
    return true
  }
  if (target.length < 2) {
    return false
  }
  const unique = [...new Set(target.split(''))]
  const hit = unique.filter(char => mine.includes(char)).length
  return hit / unique.length >= 0.6
}

/** 逐条给出初判，交给核对阶段显示与修改。 */
export function guessHits(answer: string, terms: string[]): boolean[] {
  return terms.map(term => termHit(answer, term))
}

/** 命中率 → 会／模糊／不会。这条线是全模块唯一的判定口径。 */
export function judgeByHits(hitCount: number, termCount: number): MnemonicStatus {
  if (termCount === 0) {
    return 'unknown'
  }
  const ratio = hitCount / termCount
  if (ratio >= MNEMONIC_HIT_KNOWN) {
    return 'known'
  }
  if (ratio >= MNEMONIC_HIT_FUZZY) {
    return 'fuzzy'
  }
  return 'unknown'
}

/** 反向测试只有一条要点（考点本身），判定口径换算成「一个点」。 */
export function reverseHits(answer: string, item: MnemonicItem): boolean[] {
  return [termHit(answer, item.keyword)]
}
