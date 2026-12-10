package com.jiean.project.user.controller;

import com.jiean.project.common.exception.CheckException;
import com.jiean.project.common.result.ResultBean;
import com.jiean.project.user.dto.UpdatePasswordReq;
import com.jiean.project.user.entity.SysUserInfo;
import com.jiean.project.user.service.SysUserInfoService;
import com.jiean.project.user.vo.UserLoginVO;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Set;

/**
 * 账号接口：登录、当前信息、改密、注销。
 *
 * <p>模块与应用列表接口已随 RBAC 一并移除；单机版没有多应用概念。
 *
 * @author ekko
 */
@RestController
@RequestMapping("/api/user")
public class UserInfoController {

    /** 允许初始化的来源地址：只接受本机回环，避免同网段他人抢先建号。 */
    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "0:0:0:0:0:0:0:1", "::1");

    private final SysUserInfoService users;

    public UserInfoController(SysUserInfoService users) {
        this.users = users;
    }

    /** 首次启动判定：用户表为空时前端显示「创建账号」而不是登录框。 */
    @GetMapping("/init-status")
    public ResultBean<Map<String, Boolean>> initStatus() {
        return ResultBean.ok(Map.of("initialized", users.initialized()));
    }

    /**
     * 创建首个账号，成功后直接返回登录令牌。
     *
     * <p>只在用户表为空、且请求来自本机时可用；已初始化时一律拒绝。
     */
    @PostMapping("/init")
    public ResultBean<UserLoginVO> init(@RequestBody SysUserInfo request, HttpServletRequest http) {
        if (!LOOPBACK.contains(http.getRemoteAddr())) {
            throw new CheckException("初始化只允许在本机进行");
        }
        return ResultBean.ok(users.createFirstUser(request.getUsername(), request.getPassword()));
    }

    /** 登录，返回令牌与账号基础信息。 */
    @PostMapping("/login")
    public ResultBean<UserLoginVO> login(@RequestBody SysUserInfo request) {
        return ResultBean.ok(users.login(request));
    }

    /** 当前登录账号。 */
    @PostMapping("/get-userinfo")
    public ResultBean<SysUserInfo> getUserInfo() {
        return ResultBean.ok(users.getUserInfo());
    }

    /** 修改密码，成功后所有会话失效。 */
    @PostMapping("/update-password")
    public ResultBean<Boolean> updatePassword(@RequestBody UpdatePasswordReq req) {
        return ResultBean.ok(users.updatePassword(req));
    }

    /** 注销当前令牌。 */
    @PostMapping("/logout")
    public ResultBean<Boolean> logout() {
        return ResultBean.ok(users.logout());
    }
}
