package com.jiean.project.quiz.vo;

/** 管理端单词条目。 @author ekko */
public record VocabularyWordVO(
        long id,
        String english,
        String meaning,
        String category,
        boolean enabled,
        String explanation) {}
