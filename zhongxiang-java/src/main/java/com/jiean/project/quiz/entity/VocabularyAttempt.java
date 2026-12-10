package com.jiean.project.quiz.entity;

import com.jiean.project.quiz.enums.VocabularyDirection;

import java.util.UUID;

/** 服务内部持久化题目快照与判分信息。 @author ekko */
public record VocabularyAttempt(
        UUID id,
        String ownerId,
        long wordId,
        VocabularyDirection direction,
        String english,
        String meaning,
        String category,
        String optionsJson,
        String correctOption,
        String selectedOption,
        boolean cancelled,
        String nextReviewAt,
        Integer stage) {}
