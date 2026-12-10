package com.jiean.project.quiz.vo;

import lombok.Data;

/**
 * 案例小题的最小视图，供前端把 TS 常量里的 code 映射到数据库 id。
 *
 * @author ekko
 */
@Data
public class CaseQuestionVO {
    private Long id;
    private String code;
    private String sectionCode;
    private String paperCode;
    private String kind;
    private String stem;
    private Integer score;
}
