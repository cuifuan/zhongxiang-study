package com.jiean.project.quiz.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;

import com.jiean.project.common.result.ResultBean;
import com.jiean.project.common.util.UserContextHolder;
import com.jiean.project.files.service.FileService;
import com.jiean.project.quiz.constant.QuizFigureConstants;
import com.jiean.project.quiz.dto.QuizModels.*;
import com.jiean.project.quiz.service.QuestionBankService;
import com.jiean.project.quiz.service.QuizFigureService;
import com.jiean.project.quiz.service.QuizService;

import lombok.RequiredArgsConstructor;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 中项题库练习接口，与高项共用练习逻辑，仅题库代码与领域分组不同。
 *
 * <p>路径固定 /api/quiz/zhongxiang，题库代码 ruankao-zhongxiang，教材按第 3 版排序。
 *
 * @author ekko
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/quiz/zhongxiang")
@SaCheckPermission("quiz:practice")
public class ZhongxiangQuizController {
    /** 管理页分页参数的默认值，服务层仍会再钳制一次边界。 */
    private static final String PAGE_DEFAULT = "1";

    private static final String SIZE_DEFAULT = "20";
    private final QuizService service;
    private final QuestionBankService banks;
    private final QuizFigureService figures;
    private final FileService files;

    @GetMapping("/questions")
    public ResultBean<List<Question>> questions() {
        String user = UserContextHolder.getUserId();
        long bank = banks.requireZhongxiang(user);
        return ResultBean.ok(service.questions(bank));
    }

    @GetMapping("/questions/{questionId}/figures/{fileId}/content")
    public ResponseEntity<InputStreamResource> figureContent(
            @PathVariable long questionId, @PathVariable long fileId) {
        banks.requireQuestion(UserContextHolder.getUserId(), questionId);
        var file = figures.requireFigure(questionId, fileId, QuizService.ZHONGXIANG_BANK_CODE);
        var content = files.open(file);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.getContentType()))
                .contentLength(content.size())
                .cacheControl(CacheControl.noStore())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline()
                                .filename(file.getOriginalName(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .header(QuizFigureConstants.NOSNIFF_HEADER, QuizFigureConstants.NOSNIFF_VALUE)
                .body(new InputStreamResource(content.stream()));
    }

    @GetMapping("/workspace")
    public ResultBean<Workspace> workspace() {
        String user = UserContextHolder.getUserId();
        long bank = banks.requireZhongxiang(user);
        return ResultBean.ok(service.workspace(user, bank));
    }

    @PostMapping("/sessions")
    public ResultBean<Workspace> start(@RequestBody StartRequest body) {
        String user = UserContextHolder.getUserId();
        banks.requireZhongxiang(user);
        return ResultBean.ok(service.start(user, QuizService.ZHONGXIANG_BANK_CODE, body));
    }

    @PostMapping("/sessions/{id}/answers")
    public ResultBean<Workspace> answer(@PathVariable long id, @RequestBody AnswerRequest body) {
        String user = UserContextHolder.getUserId();
        long bank = banks.requireZhongxiang(user);
        return ResultBean.ok(service.answer(user, bank, id, body));
    }

    @PutMapping("/sessions/{id}/cursor")
    public ResultBean<Workspace> cursor(@PathVariable long id, @RequestBody CursorRequest body) {
        String user = UserContextHolder.getUserId();
        long bank = banks.requireZhongxiang(user);
        return ResultBean.ok(service.cursor(user, bank, id, body));
    }

    @PostMapping("/sessions/{id}/finish")
    public ResultBean<Workspace> finish(@PathVariable long id) {
        String user = UserContextHolder.getUserId();
        long bank = banks.requireZhongxiang(user);
        return ResultBean.ok(service.finish(user, bank, id));
    }

    @PostMapping("/sessions/{id}/restart")
    public ResultBean<Workspace> restart(@PathVariable long id) {
        String user = UserContextHolder.getUserId();
        banks.requireZhongxiang(user);
        return ResultBean.ok(service.restart(user, QuizService.ZHONGXIANG_BANK_CODE, id));
    }

    @DeleteMapping("/wrong")
    public ResultBean<Workspace> clearWrong() {
        String user = UserContextHolder.getUserId();
        long bank = banks.requireZhongxiang(user);
        return ResultBean.ok(service.clearWrong(user, bank));
    }

    @GetMapping("/admin/questions")
    @SaCheckPermission("quiz:manage")
    public ResultBean<QuestionPage> adminQuestions(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = PAGE_DEFAULT) int page,
            @RequestParam(defaultValue = SIZE_DEFAULT) int size) {
        String user = UserContextHolder.getUserId();
        long bank = banks.requireZhongxiang(user);
        return ResultBean.ok(service.adminQuestions(bank, keyword, category, page, size));
    }

    /** 保存解析使用 POST：全局已为 CVE-2025-55752 禁用 PUT，这里不扩大放行白名单。 */
    @PostMapping("/admin/questions/{id}/explanation")
    @SaCheckPermission("quiz:manage")
    public ResultBean<Question> updateExplanation(
            @PathVariable long id, @RequestBody ExplanationRequest body) {
        String user = UserContextHolder.getUserId();
        long bank = banks.requireZhongxiang(user);
        return ResultBean.ok(service.updateExplanation(bank, id, body.explanation()));
    }

    @GetMapping("/admin/categories")
    @SaCheckPermission("quiz:manage")
    public ResultBean<List<String>> adminCategories() {
        String user = UserContextHolder.getUserId();
        long bank = banks.requireZhongxiang(user);
        return ResultBean.ok(service.adminCategories(bank));
    }
}
