package com.jiean.project.quiz.constant;

import java.util.List;
import java.util.Set;

/**
 * 复测任务的状态、判定取值与间隔排期规则。
 *
 * @author ekko
 */
public final class ReviewConstants {
    private ReviewConstants() {}

    /** 待复测。 */
    public static final String STATUS_PENDING = "pending";

    /** 已掌握：跨日独立答对后不再排期。 */
    public static final String STATUS_PASSED = "passed";

    /** 已放弃：不再进入队列。 */
    public static final String STATUS_FAILED = "failed";

    /** 允许的任务状态。 */
    public static final Set<String> TASK_STATUSES =
            Set.of(STATUS_PENDING, STATUS_PASSED, STATUS_FAILED);

    /** 独立答对：不给选项、不提示、自己说全。 */
    public static final String VERDICT_INDEPENDENT = "independent";

    /** 提示后答对：算学会，不算掌握。 */
    public static final String VERDICT_HINTED = "hinted";

    /** 答错。 */
    public static final String VERDICT_WRONG = "wrong";

    /** 允许提交的三种判定。 */
    public static final Set<String> VERDICTS =
            Set.of(VERDICT_INDEPENDENT, VERDICT_HINTED, VERDICT_WRONG);

    /** 未掌握时的复习间隔天数，按第几次复测取值；超出最后一档后固定最后一档。 */
    public static final List<Integer> REVIEW_INTERVAL_DAYS = List.of(1, 3, 7, 14, 30);

    /** 单条标题与考点的长度上限，避免把整段笔记写进列表。 */
    public static final int TITLE_MAX_LENGTH = 120;

    /** 判据与情境说明的长度上限。 */
    public static final int TEXT_MAX_LENGTH = 2000;

    /** 请求头里的调用令牌名称。 */
    public static final String TOKEN_HEADER = "X-Agent-Token";

    /** 本机回环地址，只有从本机发起的调用才放行。 */
    public static final Set<String> LOOPBACK_ADDRESSES = Set.of("127.0.0.1", "0:0:0:0:0:0:0:1");

    /** 队列默认返回条数。 */
    public static final int DUE_DEFAULT_LIMIT = 50;

    /** 队列最大返回条数。 */
    public static final int DUE_MAX_LIMIT = 200;
}
