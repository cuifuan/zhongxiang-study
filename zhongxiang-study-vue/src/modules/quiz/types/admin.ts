import type { QuizQuestion } from '@/api/quiz'

/** 管理页的分页查询条件。 */
export interface QuizAdminQuery {
  keyword: string
  category: string
  page: number
  size: number
}

/** 管理页的分页结果，records 复用刷题页的题目结构。 */
export interface QuizAdminQuestionPage {
  records: QuizQuestion[]
  total: number
  page: number
  size: number
}
