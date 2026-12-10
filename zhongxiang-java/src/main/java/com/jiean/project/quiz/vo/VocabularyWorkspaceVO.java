package com.jiean.project.quiz.vo;

import com.jiean.project.quiz.enums.VocabularyDirection;

/** 本人账号在指定方向的进度和待答题。 @author ekko */
public record VocabularyWorkspaceVO(
        VocabularyDirection direction,
        long totalWords,
        long newCount,
        long dueCount,
        long reviewedCount,
        String nextReviewAt,
        VocabularyQuestionVO question) {}
