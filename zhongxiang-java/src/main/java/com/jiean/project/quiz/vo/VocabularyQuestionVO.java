package com.jiean.project.quiz.vo;

import com.jiean.project.quiz.enums.VocabularyDirection;

import java.util.List;
import java.util.UUID;

/** 可刷新恢复的待答选择题，不泄露正确答案。 @author ekko */
public record VocabularyQuestionVO(
        UUID id,
        VocabularyDirection direction,
        String prompt,
        String category,
        List<VocabularyOptionVO> options) {}
