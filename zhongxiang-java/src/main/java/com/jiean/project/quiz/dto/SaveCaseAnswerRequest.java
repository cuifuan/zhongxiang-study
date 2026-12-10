package com.jiean.project.quiz.dto;

import lombok.Data;

import java.util.List;

/**
 * 案例小题作答提交请求。questionCode 与 sectionCode 只用于定位，服务端按 questionCode 查库取真实 id。
 *
 * @author ekko
 */
@Data
public class SaveCaseAnswerRequest {
    /** case_question.code，如 q1；同一大题下可重复，故同时带 sectionCode 定位。 */
    private String questionCode;
    private String sectionCode;
    /** 作答文本，可为空白（展开解析即算做过，但空白不记分）。 */
    private String answerText;
    /** 自评得分（0-100），未自评时为空。 */
    private Integer score;
    /** 自评勾选的采分点序号。 */
    private List<Integer> checkedPoints;
    /** 前端本机日期，仅记录不参与判定。 */
    private String clientDate;
}
