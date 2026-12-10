package com.jiean.project.quiz.mapper;

import com.jiean.project.quiz.vo.CaseQuestionVO;
import com.jiean.project.quiz.vo.CaseTodayVO;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 案例题清单与作答记录访问。日期一律以北京时间自然日为准。
 *
 * @author ekko
 */
@Mapper
public interface CaseAnswerMapper {

    @Select("""
            SELECT q.id, q.code, s.code AS section_code, p.code AS paper_code, p.kind, q.stem, q.score
            FROM case_question q
            JOIN case_section s ON s.id = q.section_id
            JOIN case_paper p ON p.id = s.paper_id
            ORDER BY p.id, s.sort_order, q.sort_order
            """)
    List<CaseQuestionVO> questions();

    @Select("""
            SELECT q.id
            FROM case_question q
            JOIN case_section s ON s.id = q.section_id
            WHERE q.code = #{questionCode} AND s.code = #{sectionCode}
            LIMIT 1
            """)
    Long findQuestionId(@Param("questionCode") String questionCode, @Param("sectionCode") String sectionCode);

    @Insert("""
            INSERT INTO case_answer(user_id, question_uuid, answer_text, score, checked_points,
                                    practice_date, client_date, answered_at)
            VALUES (#{user}, (SELECT uuid FROM case_question WHERE id = #{questionId}), #{answerText},
                    #{score}, #{checkedJson}, date('now','+8 hours'), #{clientDate},
                    strftime('%Y-%m-%dT%H:%M:%SZ','now'))
            ON CONFLICT (user_id, question_uuid, practice_date) DO UPDATE
            SET answer_text = excluded.answer_text,
                score = excluded.score,
                checked_points = excluded.checked_points,
                client_date = excluded.client_date,
                answered_at = excluded.answered_at
            """)
    int insertAnswer(
            @Param("user") String user,
            @Param("questionId") long questionId,
            @Param("answerText") String answerText,
            @Param("score") Integer score,
            @Param("checkedJson") String checkedJson,
            @Param("clientDate") String clientDate);

    @Select("""
            SELECT date('now','+8 hours') AS date,
                   count(*) AS answer_count,
                   count(DISTINCT a.question_uuid) AS question_count,
                   count(DISTINCT q.section_id) AS section_count,
                   (count(DISTINCT q.section_id) > 0) AS done
            FROM case_answer a
            JOIN case_question q ON q.uuid = a.question_uuid
            WHERE a.user_id = #{user}
              AND a.practice_date = date('now','+8 hours')
            """)
    CaseTodayVO today(@Param("user") String user);

    /**
     * 按自然日聚合案例作答，供「任务记录」页展示历史完成情况。
     * 只统计有作答的日期，最多回溯 90 天。
     */
    @Select("""
            SELECT a.practice_date AS date,
                   count(*) AS answer_count,
                   count(DISTINCT a.question_uuid) AS question_count,
                   count(DISTINCT q.section_id) AS section_count,
                   1 AS done
            FROM case_answer a
            JOIN case_question q ON q.uuid = a.question_uuid
            WHERE a.user_id = #{user}
            GROUP BY a.practice_date
            ORDER BY a.practice_date DESC
            LIMIT 90
            """)
    List<CaseTodayVO> history(@Param("user") String user);
}
