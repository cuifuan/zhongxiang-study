package com.jiean.project.quiz.mapper;

import com.jiean.project.quiz.dto.QuizModels.*;

import org.apache.ibatis.annotations.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 访问题库和账号练习数据。
 *
 * <p>个人表只存题库代码和题目 uuid，不存题库自增主键：题库文件整体升级后，
 * 题目序号可能变，但 uuid 不变，历史作答和错题不会错位。
 *
 * @author ekko
 */
@Mapper
public interface QuizMapper {
    /** 按题库代码查主键，供多题库共用练习逻辑。 */
    @Select("SELECT id FROM quiz_bank WHERE code=#{code}")
    Long bankIdByCode(@Param("code") String code);

    @Select("SELECT user_id FROM sys_userinfo WHERE user_id=#{user}")
    String lockUser(String user);

    @Select(
            "SELECT id, code, stem, explanation, category, subcategory, textbook_edition,"
                + " source_ref FROM quiz_question WHERE bank_id=#{bank} AND status='active' ORDER"
                + " BY id")
    List<Question> questions(long bank);

    @Select(
            "SELECT o.question_id, o.option_key, o.content, o.is_correct, o.analysis FROM"
                + " quiz_question_option o JOIN quiz_question q ON q.id=o.question_id WHERE"
                + " q.bank_id=#{bank} AND q.status='active' ORDER BY o.question_id,o.sort_order")
    List<Option> options(long bank);

    @Select(
            """
            SELECT id,code,stem,explanation,category,subcategory,textbook_edition,source_ref
            FROM quiz_question
            WHERE bank_id=#{bank} AND status='active'
              AND (#{keyword} IS NULL
                   OR lower(stem) LIKE '%'||lower(#{keyword})||'%'
                   OR lower(code) LIKE '%'||lower(#{keyword})||'%')
              AND (#{category} IS NULL OR category=#{category})
            ORDER BY id LIMIT #{size} OFFSET #{offset}
            """)
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    List<Question> adminQuestions(
            @Param("bank") long bank,
            @Param("keyword") String keyword,
            @Param("category") String category,
            @Param("size") int size,
            @Param("offset") int offset);

    @Select(
            """
            SELECT count(*) FROM quiz_question
            WHERE bank_id=#{bank} AND status='active'
              AND (#{keyword} IS NULL
                   OR lower(stem) LIKE '%'||lower(#{keyword})||'%'
                   OR lower(code) LIKE '%'||lower(#{keyword})||'%')
              AND (#{category} IS NULL OR category=#{category})
            """)
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    long adminQuestionCount(
            @Param("bank") long bank,
            @Param("keyword") String keyword,
            @Param("category") String category);

    @Select(
            "SELECT id,code,stem,explanation,category,subcategory,textbook_edition,source_ref FROM"
                    + " quiz_question WHERE id=#{id} AND bank_id=#{bank}")
    Question adminQuestion(@Param("id") long id, @Param("bank") long bank);

    @Select(
            """
            <script>
            SELECT question_id,option_key,content,is_correct,analysis FROM quiz_question_option
            WHERE question_id IN
            <foreach item='id' collection='ids' open='(' separator=',' close=')'>#{id}</foreach>
            ORDER BY question_id,sort_order
            </script>
            """)
    List<Option> optionsByIds(@Param("ids") List<Long> ids);

    @Update(
            "UPDATE quiz_question SET explanation=#{text},updated_at=strftime('%Y-%m-%dT%H:%M:%SZ','now') WHERE"
                    + " id=#{id} AND bank_id=#{bank} AND status='active'")
    int updateExplanation(
            @Param("id") long id, @Param("bank") long bank, @Param("text") String text);

    @Select(
            "SELECT DISTINCT category FROM quiz_question WHERE bank_id=#{bank} AND status='active'"
                    + " ORDER BY category")
    List<String> categories(long bank);

    @Select(
            "SELECT id,mode,title,category,practice_date,cursor,status,legacy_imported,finished_at"
                + " FROM quiz_practice_session WHERE user_id=#{user} AND"
                + " bank_code=(SELECT code FROM quiz_bank WHERE id=#{bank}) ORDER BY id DESC")
    List<Session> sessions(@Param("user") String user, @Param("bank") long bank);

    @Select(
            "SELECT"
                + " i.session_id,q.id AS question_id,q.code,i.position,i.selected_option,i.correct_option,i.is_correct,i.answered_at"
                + " FROM quiz_practice_item i JOIN quiz_practice_session s ON s.id=i.session_id"
                + " JOIN quiz_question q ON q.uuid=i.question_uuid WHERE s.user_id=#{user} AND"
                + " s.bank_code=(SELECT code FROM quiz_bank WHERE id=#{bank}) ORDER BY"
                + " i.session_id,i.position")
    List<Item> items(@Param("user") String user, @Param("bank") long bank);

    @Select(
            "SELECT q.code,p.wrong_count AS count,p.last_wrong_date AS last,p.last_wrong_option AS"
                + " pick FROM quiz_user_question p JOIN quiz_question q ON q.uuid=p.question_uuid"
                + " WHERE p.user_id=#{user} AND q.bank_id=#{bank} AND p.wrong_active ORDER BY"
                + " p.wrong_count DESC,q.id")
    List<Wrong> wrong(@Param("user") String user, @Param("bank") long bank);

    @Select(
            "SELECT q.id FROM quiz_user_question p JOIN quiz_question q ON q.uuid=p.question_uuid"
                    + " WHERE p.user_id=#{user} AND q.bank_id=#{bank} AND p.correct_count>0")
    List<Long> answeredCorrectly(@Param("user") String user, @Param("bank") long bank);

    @Select(
            "SELECT (SELECT count(*) FROM quiz_practice_session s WHERE s.user_id=#{user} AND"
                + " s.bank_code=(SELECT code FROM quiz_bank WHERE id=#{bank}) AND (s.mode<>'quick'"
                + " OR EXISTS (SELECT 1 FROM quiz_practice_item i WHERE i.session_id=s.id AND"
                + " i.selected_option IS NOT NULL))) + (SELECT count(*) FROM quiz_user_question p"
                + " JOIN quiz_question q ON q.uuid=p.question_uuid WHERE p.user_id=#{user} AND"
                + " q.bank_id=#{bank})")
    long dataCount(@Param("user") String user, @Param("bank") long bank);

    @Select(
            value =
                    "INSERT INTO"
                        + " quiz_practice_session(user_id,bank_code,mode,title,category,practice_date,status,cursor,legacy_imported,finished_at)"
                        + " VALUES(#{user},(SELECT code FROM quiz_bank WHERE id=#{bank}),#{s.mode},#{s.title},#{s.category},#{s.practiceDate},#{s.status},#{s.cursor},#{s.legacyImported},CASE"
                        + " WHEN #{s.status}='finished' THEN strftime('%Y-%m-%dT%H:%M:%SZ','now') ELSE NULL END)"
                        + " RETURNING id",
            affectData = true)
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    Long insertSession(
            @Param("user") String user, @Param("bank") long bank, @Param("s") Session session);

    @Insert(
            "INSERT INTO"
                + " quiz_practice_item(session_id,question_uuid,position,correct_option,selected_option,is_correct,answered_at)"
                + " VALUES(#{session},(SELECT uuid FROM quiz_question WHERE id=#{item.questionId}),#{item.position},#{item.correctOption},#{item.selectedOption},#{item.isCorrect},CASE"
                + " WHEN #{item.selectedOption} IS NOT NULL THEN strftime('%Y-%m-%dT%H:%M:%SZ','now')"
                + " ELSE NULL END)")
    void insertItem(@Param("session") long session, @Param("item") Item item);

    @Update(
            "UPDATE quiz_practice_item SET"
                + " selected_option=#{pick},is_correct=(#{pick}=correct_option),answered_at=strftime('%Y-%m-%dT%H:%M:%SZ','now')"
                + " WHERE session_id=#{session} AND"
                + " question_uuid=(SELECT uuid FROM quiz_question WHERE id=#{question}) AND"
                + " selected_option IS NULL")
    int answer(
            @Param("session") long session,
            @Param("question") long question,
            @Param("pick") String pick);

    @Update(
            "UPDATE quiz_practice_item SET"
                + " selected_option=#{pick},is_correct=(#{pick}=correct_option),answered_at=strftime('%Y-%m-%dT%H:%M:%SZ','now')"
                + " WHERE session_id=#{session} AND"
                + " question_uuid=(SELECT uuid FROM quiz_question WHERE id=#{question})")
    void reviseTestAnswer(
            @Param("session") long session,
            @Param("question") long question,
            @Param("pick") String pick);

    @Update(
            "UPDATE quiz_practice_session SET cursor=#{cursor} WHERE id=#{session} AND"
                    + " user_id=#{user}")
    void cursor(
            @Param("user") String user,
            @Param("session") long session,
            @Param("cursor") int cursor);

    @Update(
            "UPDATE quiz_practice_session SET"
                    + " status='finished',finished_at=strftime('%Y-%m-%dT%H:%M:%SZ','now') WHERE"
                    + " id=#{session} AND user_id=#{user} AND status='active'")
    void finish(@Param("user") String user, @Param("session") long session);

    @Update(
            "UPDATE quiz_practice_session SET status='abandoned' WHERE user_id=#{user} AND"
                    + " bank_code=(SELECT code FROM quiz_bank WHERE id=#{bank}) AND"
                    + " mode='daily' AND status='active' AND practice_date<#{date}")
    void abandonStaleDaily(
            @Param("user") String user, @Param("bank") long bank, @Param("date") LocalDate date);

    @Update(
            "UPDATE quiz_practice_session SET status='abandoned' WHERE user_id=#{user} AND"
                    + " bank_code=(SELECT code FROM quiz_bank WHERE id=#{bank}) AND mode IN"
                    + " ('domain','wrong') AND status='active'")
    void abandonDomain(@Param("user") String user, @Param("bank") long bank);

    @Insert(
            """
        INSERT INTO quiz_user_question(user_id,question_uuid,correct_count,wrong_count,wrong_active,last_wrong_option,last_wrong_date,updated_at)
        SELECT #{user},q.uuid,
               CASE WHEN #{correct} THEN 1 ELSE 0 END,
               CASE WHEN #{correct} THEN 0 ELSE 1 END,
               CASE WHEN #{correct} THEN 0 ELSE 1 END,
               CASE WHEN #{correct} THEN NULL ELSE #{pick} END,
               CASE WHEN #{correct} THEN NULL ELSE #{date} END,
               strftime('%Y-%m-%dT%H:%M:%SZ','now')
        FROM quiz_question q WHERE q.id=#{question}
        ON CONFLICT(user_id,question_uuid) DO UPDATE SET
          correct_count=quiz_user_question.correct_count+EXCLUDED.correct_count,
          wrong_count=quiz_user_question.wrong_count+EXCLUDED.wrong_count,
          wrong_active=quiz_user_question.wrong_active OR
            (EXCLUDED.wrong_active AND (quiz_user_question.last_wrong_date IS NULL
                OR EXCLUDED.last_wrong_date >= quiz_user_question.last_wrong_date)),
          last_wrong_option=CASE WHEN EXCLUDED.wrong_active AND (quiz_user_question.last_wrong_date IS NULL
                OR EXCLUDED.last_wrong_date >= quiz_user_question.last_wrong_date)
            THEN EXCLUDED.last_wrong_option ELSE quiz_user_question.last_wrong_option END,
          last_wrong_date=CASE WHEN EXCLUDED.wrong_active AND (quiz_user_question.last_wrong_date IS NULL
                OR EXCLUDED.last_wrong_date >= quiz_user_question.last_wrong_date)
            THEN EXCLUDED.last_wrong_date ELSE quiz_user_question.last_wrong_date END,
          updated_at=strftime('%Y-%m-%dT%H:%M:%SZ','now')
        """)
    void progress(
            @Param("user") String user,
            @Param("question") long question,
            @Param("correct") boolean correct,
            @Param("pick") String pick,
            @Param("date") LocalDate date);

    @Update(
            """
            UPDATE quiz_user_question SET wrong_active=0,updated_at=strftime('%Y-%m-%dT%H:%M:%SZ','now')
            WHERE user_id=#{user}
              AND question_uuid=(SELECT uuid FROM quiz_question WHERE id=#{question})
              AND wrong_active
              AND (SELECT count(DISTINCT date(i.answered_at,'+8 hours'))
                   FROM quiz_practice_item i
                   JOIN quiz_practice_session s ON s.id=i.session_id
                   WHERE s.user_id=#{user}
                     AND i.question_uuid=quiz_user_question.question_uuid
                     AND NOT s.legacy_imported AND i.is_correct
                     AND (s.mode IN ('chapter_wrong','wrong')
                          OR (s.mode IN ('chapter_test','module_test','mock') AND s.status='finished'))
                     AND date(i.answered_at,'+8 hours') > quiz_user_question.last_wrong_date)
                  >= #{days}
            """)
    void retireReviewedWrong(
            @Param("user") String user, @Param("question") long question, @Param("days") int days);

    @Update(
            "UPDATE quiz_user_question SET wrong_active=0,updated_at=strftime('%Y-%m-%dT%H:%M:%SZ','now')"
                    + " WHERE user_id=#{user} AND question_uuid IN (SELECT uuid FROM quiz_question"
                    + " WHERE bank_id=#{bank})")
    void clearWrong(@Param("user") String user, @Param("bank") long bank);

    @Insert(
            """
        INSERT INTO quiz_user_question(user_id,question_uuid,correct_count,wrong_count,wrong_active,last_wrong_option,last_wrong_date,legacy_imported_at)
        VALUES(#{user},(SELECT uuid FROM quiz_question WHERE id=#{question}),#{right},#{wrong},#{active},#{pick},#{date},strftime('%Y-%m-%dT%H:%M:%SZ','now'))
        """)
    void importProgress(
            @Param("user") String user,
            @Param("question") long question,
            @Param("right") int right,
            @Param("wrong") int wrong,
            @Param("active") boolean active,
            @Param("pick") String pick,
            @Param("date") LocalDate date);
}
