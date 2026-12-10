package com.jiean.project.quiz.vo;

import java.util.List;

/** 单词库分页结果。 @author ekko */
public record VocabularyWordPageVO(
        List<VocabularyWordVO> records, long total, int page, int size) {}
