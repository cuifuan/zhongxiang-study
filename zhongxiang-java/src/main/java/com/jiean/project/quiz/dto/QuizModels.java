package com.jiean.project.quiz.dto;

import com.jiean.project.quiz.vo.QuizFigureVO;

import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 现有刷题请求与响应类型集合。
 *
 * @author ekko
 */
public final class QuizModels {
    private QuizModels() {}

    /**
     * 题目正文与选项数据。
     *
     * @author ekko
     */
    @Data
    public static class Question {
        private Long id;
        private String code;
        private String stem;
        private String explanation;
        private String category;
        private String subcategory;
        private Integer textbookEdition;
        private String sourceRef;
        private List<Option> options;
        private List<QuizFigureVO> figures;

        public String answer() {
            return options.stream()
                    .filter(Option::getIsCorrect)
                    .findFirst()
                    .orElseThrow()
                    .getOptionKey();
        }
    }

    /**
     * 题目选项数据。
     *
     * @author ekko
     */
    @Data
    public static class Option {
        private Long questionId;
        private String optionKey;
        private String content;
        private Boolean isCorrect;
        private String analysis;
    }

    /**
     * 练习轮次及有序题目数据。
     *
     * @author ekko
     */
    @Data
    public static class Session {
        private Long id;
        private String mode;
        private String title;
        private String category;
        private LocalDate practiceDate;
        private Integer cursor;
        private String status;
        private Boolean legacyImported;
        private String finishedAt;
        private List<Item> items;
    }

    /**
     * 轮次内的题目与作答结果。
     *
     * @author ekko
     */
    @Data
    public static class Item {
        private Long sessionId;
        private Long questionId;
        private String code;
        private Integer position;
        private String selectedOption;
        private String correctOption;
        private Boolean isCorrect;
        private String answeredAt;
    }

    /**
     * 错题本条目。
     *
     * @author ekko
     */
    @Data
    public static class Wrong {
        private String code;
        private Integer count;
        private LocalDate last;
        private String pick;
    }

    /**
     * 当前账号的刷题工作区数据。
     *
     * @author ekko
     */
    public record Workspace(
            LocalDate today, List<Session> sessions, List<Wrong> wrong, boolean hasData) {}

    /**
     * 开始练习的请求参数。
     *
     * @author ekko
     */
    public record StartRequest(String mode, String category) {}

    /**
     * 提交题目答案的请求参数。
     *
     * @author ekko
     */
    public record AnswerRequest(String questionCode, String optionKey) {}

    /**
     * 更新当前题目位置的请求参数。
     *
     * @author ekko
     */
    public record CursorRequest(Integer cursor) {}

    /**
     * 题库管理分页结果。
     *
     * @author ekko
     */
    public record QuestionPage(List<Question> records, long total, int page, int size) {}

    /**
     * 保存题目解析的请求参数。
     *
     * @author ekko
     */
    public record ExplanationRequest(String explanation) {}
}
