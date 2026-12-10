package com.jiean.project.quiz.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;

import com.jiean.project.common.result.ResultBean;
import com.jiean.project.common.util.UserContextHolder;
import com.jiean.project.quiz.dto.RateMnemonicRequest;
import com.jiean.project.quiz.dto.UpdateMnemonicAnswerRequest;
import com.jiean.project.quiz.service.QuizMnemonicService;
import com.jiean.project.quiz.vo.QuizMnemonicVO;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 中项助记词训练接口：拉取速记清单、提交自评、重置本人进度。
 *
 * <p>路径挂在中项题库下，复用 quiz:practice 权限。
 *
 * @author ekko
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/quiz/zhongxiang/mnemonics")
@SaCheckPermission("quiz:practice")
public class QuizMnemonicController {
    private final QuizMnemonicService service;

    @GetMapping
    public ResultBean<List<QuizMnemonicVO>> list() {
        return ResultBean.ok(service.list(UserContextHolder.getUserId()));
    }

    @PostMapping("/{id}/rate")
    public ResultBean<QuizMnemonicVO> rate(
            @PathVariable long id, @RequestBody RateMnemonicRequest request) {
        return ResultBean.ok(service.rate(UserContextHolder.getUserId(), id, request));
    }

    @PostMapping("/reset")
    public ResultBean<Integer> reset() {
        return ResultBean.ok(service.reset(UserContextHolder.getUserId()));
    }

    /** 改写某条的标准答案；关键词不在可改范围内。走 POST，避开全局 PUT 拦截。 */
    @PostMapping("/{id}/answer")
    public ResultBean<QuizMnemonicVO> updateAnswer(
            @PathVariable long id, @RequestBody UpdateMnemonicAnswerRequest request) {
        return ResultBean.ok(service.updateAnswer(UserContextHolder.getUserId(), id, request));
    }
}
