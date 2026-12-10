package com.jiean.project.quiz.vo;

import lombok.Data;

/**
 * 当日案例作答统计，供每日任务自动判定「案例 1 道」是否完成。
 *
 * @author ekko
 */
@Data
public class CaseTodayVO {
    /** 服务端 Asia/Shanghai 自然日。 */
    private String date;
    /** 今日提交的小题作答条数（含同一小题多次提交）。 */
    private Integer answerCount;
    /** 今日作答过的不同小题数。 */
    private Integer questionCount;
    /** 今日作答过的不同大题（案例题）数——「今天做了几道案例」看这个。 */
    private Integer sectionCount;
    /** 今日是否至少做过一道案例（等价于 sectionCount>0）。 */
    private Boolean done;
}
