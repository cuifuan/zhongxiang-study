package com.jiean.project.quiz.mapper;

import com.jiean.project.quiz.entity.QuizQuestionFigure;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 读写题图关联，不跨模块访问文件元数据。
 *
 * <p>题库里只存素材键（file_key），文件编号在个人库的 sys_file 里；读取时按对象键回查，
 * 这样题库文件整体更换后，题图仍指向同一份素材。
 *
 * @author ekko
 */
@Mapper
public interface QuizFigureMapper {
    @Select(
            "SELECT f.question_id,s.id AS file_id,f.caption,f.sort_order FROM quiz_question_figure f"
                    + " JOIN quiz_question q ON q.id=f.question_id LEFT JOIN sys_file s ON"
                    + " s.object_key=f.file_key WHERE q.bank_id=#{bank} AND q.status=#{status}"
                    + " ORDER BY f.question_id,f.sort_order")
    List<QuizQuestionFigure> inBank(@Param("bank") long bank, @Param("status") String status);

    @Select(
            "SELECT q.id FROM quiz_question q JOIN quiz_bank b ON b.id=q.bank_id WHERE"
                    + " q.id=#{question} AND b.code=#{bankCode} AND q.status=#{status}")
    Long lockActiveQuestion(
            @Param("question") long question,
            @Param("bankCode") String bankCode,
            @Param("status") String status);

    @Select(
            "SELECT EXISTS(SELECT 1 FROM quiz_question_figure f"
                    + " JOIN quiz_question q ON q.id=f.question_id"
                    + " JOIN quiz_bank b ON b.id=q.bank_id"
                    + " JOIN sys_file s ON s.object_key=f.file_key"
                    + " WHERE f.question_id=#{question} AND s.id=#{file} AND q.status=#{status}"
                    + " AND b.code=#{bankCode})")
    boolean linked(
            @Param("question") long question,
            @Param("file") long file,
            @Param("bankCode") String bankCode,
            @Param("status") String status);

    @Select(
            "SELECT COALESCE(MAX(sort_order)+1,0) FROM quiz_question_figure WHERE question_id=#{question}")
    int nextOrder(long question);

    @Insert(
            "INSERT INTO quiz_question_figure(question_id,file_key,caption,sort_order)"
                    + " SELECT #{questionId},s.object_key,#{caption},#{sortOrder} FROM sys_file s"
                    + " WHERE s.id=#{fileId}"
                    + " ON CONFLICT(question_id,file_key) DO UPDATE SET caption=excluded.caption")
    void attach(QuizQuestionFigure figure);
}
