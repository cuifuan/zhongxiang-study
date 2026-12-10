export interface QuestionBank { id: number; name: string; bankType: 'choice' | 'vocabulary'; code: string }
export interface BankQuestionInput { stem: string; category: string; explanation: string; options: string[]; correctOption: string }

export interface QuizStudyDay { date: string; answered: number; wrong: number }
export interface QuizStudyStats { totalQuestions: number; wrongQuestions: number; todayAnswered: number; days: QuizStudyDay[] }
