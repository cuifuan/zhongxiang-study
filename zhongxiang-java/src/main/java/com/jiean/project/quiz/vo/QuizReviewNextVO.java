package com.jiean.project.quiz.vo;

import lombok.Data;

import java.util.List;

/**
 * 下一轮起点：最近一次复测留下的接续说明，加上最早到期的待办。
 *
 * @author ekko
 */
@Data
public class QuizReviewNextVO {
    /** 最近一次复测写入的「下次从这里开始」，没有则为空。 */
    private String nextStart;

    /** 按到期时间排序的待复测任务，最多返回前几条。 */
    private List<QuizReviewTaskVO> tasks;
}
