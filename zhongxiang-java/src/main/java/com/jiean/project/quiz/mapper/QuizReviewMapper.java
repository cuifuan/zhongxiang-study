package com.jiean.project.quiz.mapper;

import com.jiean.project.quiz.entity.QuizReviewAttempt;
import com.jiean.project.quiz.entity.QuizReviewTask;
import com.jiean.project.quiz.vo.QuizReviewTaskVO;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 访问题库复测任务与复测记录。
 *
 * <p>任务里存题目 uuid，题目原文在题库文件中；题库更新后任务仍能取到最新题干与解析。
 *
 * @author ekko
 */
@Mapper
public interface QuizReviewMapper {
    /** 待复测队列，按到期日与创建顺序排序，同时带出题目原文与解析。 */
    @Select(
            """
            SELECT t.id, q.id AS question_id, q.code AS question_code, t.title, t.category,
                   t.subcategory, t.criterion, t.context, t.status, t.last_verdict,
                   t.cross_day, t.review_count, t.due_date, t.next_review_at,
                   t.last_attempt_at, t.source_ref, q.stem, q.explanation
            FROM quiz_review_task t
            LEFT JOIN quiz_question q ON q.uuid = t.question_uuid
            WHERE t.user_id = #{userId} AND t.status = 'pending'
              AND (#{onlyDue} = 0 OR t.due_date IS NULL OR t.due_date <= date('now','+8 hours'))
            ORDER BY COALESCE(t.due_date, date('now','+8 hours')), (t.next_review_at IS NULL),
                     t.next_review_at, t.id
            LIMIT #{limit}
            """)
    List<QuizReviewTaskVO> due(
            @Param("userId") String userId,
            @Param("onlyDue") boolean onlyDue,
            @Param("limit") int limit);

    /** 单条复测任务，同时校验账号归属。 */
    @Select(
            """
            SELECT t.id, q.id AS question_id, q.code AS question_code, t.title, t.category,
                   t.subcategory, t.criterion, t.context, t.status, t.last_verdict,
                   t.cross_day, t.review_count, t.due_date, t.next_review_at,
                   t.last_attempt_at, t.source_ref, q.stem, q.explanation
            FROM quiz_review_task t
            LEFT JOIN quiz_question q ON q.uuid = t.question_uuid
            WHERE t.user_id = #{userId} AND t.id = #{id}
            """)
    QuizReviewTaskVO task(@Param("userId") String userId, @Param("id") long id);

    /** 最近一次复测留下的「下次从这里开始」。 */
    @Select(
            """
            SELECT next_start
            FROM quiz_review_attempt
            WHERE user_id = #{userId} AND next_start IS NOT NULL AND next_start <> ''
            ORDER BY attempted_at DESC
            LIMIT 1
            """)
    String latestNextStart(@Param("userId") String userId);

    /** 新建复测任务，写入后回填主键。 */
    @Insert(
            """
            INSERT INTO quiz_review_task
                (user_id, bank_code, question_uuid, title, category, subcategory, criterion,
                 context, status, due_date, source_ref)
            VALUES
                (#{userId}, (SELECT code FROM quiz_bank WHERE id = #{bankId}),
                 (SELECT uuid FROM quiz_question WHERE id = #{questionId}),
                 #{title}, #{category}, #{subcategory},
                 #{criterion}, #{context}, #{status}, #{dueDate}, #{sourceRef})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertTask(QuizReviewTask task);

    /** 写入一次复测记录。 */
    @Insert(
            """
            INSERT INTO quiz_review_attempt
                (task_id, user_id, verdict, cross_day, context, answer, criterion, note,
                 next_start, attempted_at)
            VALUES
                (#{taskId}, #{userId}, #{verdict}, #{crossDay}, #{context}, #{answer},
                 #{criterion}, #{note}, #{nextStart}, #{attemptedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertAttempt(QuizReviewAttempt attempt);

    /** 按本次判定刷新任务状态与排期；判据和情境只在传入非空时覆盖。 */
    @Update(
            """
            UPDATE quiz_review_task
            SET status = #{status},
                last_verdict = #{lastVerdict},
                cross_day = #{crossDay},
                review_count = #{reviewCount},
                due_date = #{dueDate},
                next_review_at = #{nextReviewAt},
                last_attempt_at = #{lastAttemptAt},
                criterion = COALESCE(#{criterion}, criterion),
                context = COALESCE(#{context}, context),
                updated_at = strftime('%Y-%m-%dT%H:%M:%SZ','now')
            WHERE id = #{id} AND user_id = #{userId}
            """)
    int updateAfterAttempt(QuizReviewTask task);
}
