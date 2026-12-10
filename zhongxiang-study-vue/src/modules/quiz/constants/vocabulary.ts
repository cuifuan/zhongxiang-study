export const VOCABULARY_API = '/api/quiz/vocabulary'
export const VOCABULARY_PATH = '/quiz/words'
export const ZHONGXIANG_VOCABULARY_PATH = '/zhongxiang/vocabulary'
/** 旧地址保留重定向，避免收藏夹失效。 */
export const LEGACY_VOCABULARY_PATH = '/gaoxiang/vocabulary'
export const ZHONGXIANG_VOCABULARY_TITLE = '单词题库'
export const VOCABULARY_BANK_CODE = 'zhongxiang-vocabulary'
export const VOCABULARY_ROUND_SIZE = 10
export const VOCABULARY_PAGE_SIZE = 20
export const VOCABULARY_ENGLISH_LIMIT = 80
export const VOCABULARY_MEANING_LIMIT = 160
export const VOCABULARY_CATEGORY_LIMIT = 40
export const VOCABULARY_IMPORT_LIMIT = 60000
export const VOCABULARY_DIRECTIONS = [
  { value: 'CN_EN', label: '汉译英' },
  { value: 'EN_CN', label: '英译汉' },
] as const

export const QUIZ_PRACTICE_PERMISSION = 'quiz:practice'

export const VOCABULARY_PRACTICE_QUERY_VALUE = '1'
