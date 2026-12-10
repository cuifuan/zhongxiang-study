package com.jiean.project.quiz.vo;

import java.util.UUID;

/** 仅在本人提交后返回的答案和复习安排。 @author ekko */
public record VocabularyAnswerVO(
        UUID id,
        String selectedOption,
        String correctOption,
        boolean correct,
        String english,
        String meaning,
        int stage,
        String nextReviewAt,
        String explanation) {}
