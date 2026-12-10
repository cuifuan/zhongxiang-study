package com.jiean.project.quiz.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;

import com.jiean.project.common.result.ResultBean;
import com.jiean.project.common.util.UserContextHolder;
import com.jiean.project.quiz.dto.*;
import com.jiean.project.quiz.enums.VocabularyDirection;
import com.jiean.project.quiz.service.VocabularyService;
import com.jiean.project.quiz.vo.*;
import com.jiean.project.quiz.constant.QuizPermissions;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** 沿用刷题系统权限，所有进度只使用登录账号，不接受指定他人账号。 @author ekko */
@RestController
@RequestMapping("/api/quiz/vocabulary")
@RequiredArgsConstructor
@SaCheckPermission(QuizPermissions.QUIZ_PRACTICE)
public class VocabularyController {
    private final VocabularyService service;

    @GetMapping("/workspace")
    public ResultBean<VocabularyWorkspaceVO> workspace(
            @RequestParam VocabularyDirection direction) {
        return ResultBean.ok(service.workspace(UserContextHolder.getUserId(), direction));
    }

    @PostMapping("/next")
    public ResultBean<VocabularyWorkspaceVO> next(@RequestParam VocabularyDirection direction) {
        return ResultBean.ok(service.next(UserContextHolder.getUserId(), direction));
    }

    @PostMapping("/attempts/{id}/answer")
    public ResultBean<VocabularyAnswerVO> answer(
            @PathVariable UUID id, @RequestBody VocabularyAnswerRequest body) {
        return ResultBean.ok(service.answer(UserContextHolder.getUserId(), id, body));
    }

    @GetMapping("/admin/words")
    public ResultBean<VocabularyWordPageVO> page(
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResultBean.ok(service.page(UserContextHolder.getUserId(), keyword, page, size));
    }

    @PostMapping("/admin/words")
    public ResultBean<VocabularyWordVO> create(@RequestBody VocabularyWordRequest body) {
        return ResultBean.ok(service.save(UserContextHolder.getUserId(), null, body));
    }

    @PostMapping("/admin/words/{id}")
    public ResultBean<VocabularyWordVO> update(
            @PathVariable long id, @RequestBody VocabularyWordRequest body) {
        return ResultBean.ok(service.save(UserContextHolder.getUserId(), id, body));
    }

    @PostMapping("/admin/import")
    public ResultBean<VocabularyImportVO> importWords(@RequestBody VocabularyImportRequest body) {
        return ResultBean.ok(service.importWords(UserContextHolder.getUserId(), body));
    }
}
