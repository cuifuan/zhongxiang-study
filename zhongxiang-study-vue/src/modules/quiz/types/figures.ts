export interface QuizFigure {
  questionId: number
  fileId: number
  caption: string
  sortOrder: number
}

export interface QuizFigureState extends QuizFigure {
  url: string
  loading: boolean
  error: string
}
