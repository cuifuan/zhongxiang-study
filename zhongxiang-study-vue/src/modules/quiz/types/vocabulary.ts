export type VocabularyDirection = 'CN_EN' | 'EN_CN'
export interface VocabularyWord { id: number; english: string; meaning: string; category: string; enabled: boolean; explanation?: string }
export type VocabularyWordInput = Omit<VocabularyWord, 'id'>
export interface VocabularyWordPage { records: VocabularyWord[]; total: number; page: number; size: number }
export interface VocabularyOption { key: string; text: string }
export interface VocabularyQuestion { id: string; direction: VocabularyDirection; prompt: string; category: string; options: VocabularyOption[] }
export interface VocabularyAnswer { id: string; selectedOption: string; correctOption: string; correct: boolean; english: string; meaning: string; stage: number; nextReviewAt: string; explanation?: string }
export interface VocabularyWorkspace { direction: VocabularyDirection; totalWords: number; newCount: number; dueCount: number; reviewedCount: number; nextReviewAt: string | null; question: VocabularyQuestion | null }
export interface VocabularyImportResult { inserted: number; skipped: number }
