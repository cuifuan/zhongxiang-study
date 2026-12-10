package com.jiean.project.quiz.dto;

import lombok.Data;

/**
 * 提交一次复测结果的请求。
 *
 * @author ekko
 */
@Data
public class CreateReviewAttemptRequest {
    /** 判定：independent 独立答对／hinted 提示后答对／wrong 答错。 */
    private String verdict;

    /** 是否隔日复测；当日多轮只记提示后正确，不算跨日通过。 */
    private Boolean crossDay;

    /** 这一轮换的情境。 */
    private String context;

    /** 用户的实际作答，原话记录。 */
    private String answer;

    /** 当轮判据，若这一轮讲出了更好的判据就写在这里。 */
    private String criterion;

    /** 改判原因或备注。 */
    private String note;

    /** 下一轮从这里开始。 */
    private String nextStart;
}
