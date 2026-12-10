/** 题库管理接口前缀，与服务端 QuizController 的 /admin 路由保持一致。 */
export const QUIZ_ADMIN_API_PATH = '/api/quiz/zhongxiang/admin'

/** 管理页可选的分页大小。 */
export const QUIZ_ADMIN_PAGE_SIZES = [20, 50, 100] as const

/** 管理页默认分页大小。 */
export const QUIZ_ADMIN_DEFAULT_PAGE_SIZE = QUIZ_ADMIN_PAGE_SIZES[0]

export const QUIZ_EXPLANATION_PERMISSION = 'quiz:manage'
