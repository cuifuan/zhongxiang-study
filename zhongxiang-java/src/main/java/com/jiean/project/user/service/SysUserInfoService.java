package com.jiean.project.user.service;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.SaLoginModel;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.jiean.project.common.exception.CheckException;
import com.jiean.project.common.util.StrUtil;
import com.jiean.project.common.util.UserContextHolder;
import com.jiean.project.user.dto.UpdatePasswordReq;
import com.jiean.project.user.entity.SysUserInfo;
import com.jiean.project.user.mapper.UserInfoMapper;
import com.jiean.project.user.vo.UserLoginVO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 本地账号的登录、改密与注销。
 *
 * <p>单机版去掉了角色与应用授权：登录成功即代表拥有本机全部功能。
 *
 * @author ekko
 */
@Service
@RequiredArgsConstructor
public class SysUserInfoService extends ServiceImpl<UserInfoMapper, SysUserInfo> {

    private final PasswordService passwords;

    /** 仅用于初始化时把占位题库归属改写为真实账号。 */
    private final JdbcTemplate jdbc;

    // 单实例内存会话：与改密共用服务实例锁，覆盖凭据读取到会话发放的整个过程。
    public synchronized UserLoginVO login(SysUserInfo request) {
        if (request == null || StrUtil.isBlank(request.getUsername()) || StrUtil.isBlank(request.getPassword())) {
            throw new CheckException("用户名或密码错误!");
        }

        LambdaQueryWrapper<SysUserInfo> query = Wrappers.<SysUserInfo>lambdaQuery()
                .eq(SysUserInfo::getUsername, request.getUsername());
        SysUserInfo user = this.getOne(query);
        if (user == null || !passwords.matches(request.getPassword(), user.getPassword())) {
            throw new CheckException("用户名或密码错误!");
        }
        if (StrUtil.isBlank(user.getUserId())) {
            throw new CheckException("账号编号未配置，请联系管理员");
        }

        UserLoginVO loginVO = new UserLoginVO();
        loginVO.setId(user.getId());
        loginVO.setUserId(user.getUserId());
        loginVO.setUsername(user.getUsername());
        loginVO.setAvatarUrl(user.getAvatarUrl());
        loginVO.setPhone(user.getPhone());

        // 在发放前确定本次令牌，部分发放失败也只清理本次登录。
        String token = StpUtil.getStpLogic().createTokenValue(user.getUserId(), null,
                SaManager.getConfig().getTimeout(), null);
        try {
            StpUtil.login(user.getUserId(), new SaLoginModel().setToken(token));
            SysUserInfo sessionUser = new SysUserInfo();
            BeanUtils.copyProperties(user, sessionUser);
            sessionUser.setPassword(null);
            StpUtil.getSession().set(UserContextHolder.USER_KEY, sessionUser);
            loginVO.setToken(token);
            return loginVO;
        } catch (RuntimeException failure) {
            try {
                StpUtil.logoutByTokenValue(token);
                var session = StpUtil.getSessionByLoginId(user.getUserId(), false);
                if (session != null) {
                    session.removeTokenSign(token);
                    session.logoutByTokenSignCountToZero();
                }
            } catch (RuntimeException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            } finally {
                StpUtil.getStpLogic().deleteTokenToIdMapping(token);
            }
            throw failure;
        }
    }

    /**
     * 是否已完成初始化。用户表为空即视为首次启动。
     *
     * @author ekko
     */
    public boolean initialized() {
        return this.count() > 0;
    }

    /**
     * 创建首个账号，仅当用户表为空时可用。
     *
     * <p>创建成功后直接发放登录令牌，避免用户再输一次口令。
     * 题库归属由建库脚本写成占位账号 {@code __SYSTEM__}，此处一并转给首个用户，
     * 否则题库不属于任何人，所有练习接口都会被归属校验拒绝。
     *
     * @author ekko
     */
    public synchronized UserLoginVO createFirstUser(String username, String password) {
        if (initialized()) {
            throw new CheckException("已完成初始化，请直接登录");
        }
        if (StrUtil.isBlank(username) || StrUtil.isBlank(password)) {
            throw new CheckException("请填写用户名和密码");
        }
        String name = username.trim();
        if (name.length() < 2 || name.length() > 32) {
            throw new CheckException("用户名长度需在 2 到 32 之间");
        }
        if (password.length() < 8 || password.length() > 20) {
            throw new CheckException("密码长度需在 8 到 20 之间");
        }

        SysUserInfo user = new SysUserInfo();
        user.setUsername(name);
        user.setPassword(passwords.encode(password));
        user.setUserId("U" + Long.toString(System.currentTimeMillis(), 36).toUpperCase());
        if (!this.save(user)) {
            throw new CheckException("账号创建失败");
        }
        // 题库归属交还给首个用户；SQLite 版题库表不设外键，占位账号可以是虚拟值。
        jdbc.update("UPDATE quiz_bank SET owner_id = ? WHERE owner_id = '__SYSTEM__'", user.getUserId());

        SysUserInfo login = new SysUserInfo();
        login.setUsername(name);
        login.setPassword(password);
        return login(login);
    }

    public SysUserInfo getUserInfo() {        SysUserInfo user = getCurrentUserFromDatabase();
        SysUserInfo response = new SysUserInfo();
        BeanUtils.copyProperties(user, response);
        response.setPassword(null);
        return response;
    }

    public synchronized Boolean updatePassword(UpdatePasswordReq req) {
        SysUserInfo user = getCurrentUserFromDatabase();
        if (req == null || StrUtil.isBlank(req.getOldPass()) || StrUtil.isBlank(req.getNewPass())) {
            throw new CheckException("请填写旧密码和新密码");
        }
        if (!passwords.matches(req.getOldPass(), user.getPassword())) {
            throw new CheckException("旧密码输入错误!");
        }
        if (req.getNewPass().length() > 20) {
            throw new CheckException("新密码不能大于 20 位!");
        }
        if (req.getNewPass().length() < 8) {
            throw new CheckException("新密码不能少于 8 位!");
        }

        String newPassword = passwords.encode(req.getNewPass());
        List<String> oldTokens = List.copyOf(StpUtil.getTokenValueListByLoginId(user.getUserId()));
        boolean updated = this.lambdaUpdate().eq(SysUserInfo::getUserId, user.getUserId())
                .set(SysUserInfo::getPassword, newPassword).update();
        if (!updated) {
            throw new CheckException("密码更新失败");
        }
        try {
            StpUtil.logout(user.getUserId());
        } catch (RuntimeException failure) {
            // 凭据已经更新，逐令牌撤销作为补偿，不将部分完成误报为普通成功。
            for (String token : oldTokens) {
                StpUtil.getStpLogic().deleteTokenToIdMapping(token);
            }
            throw new CheckException("密码已更新，但登录状态清理失败，请使用新密码重新登录");
        }
        return true;
    }

    /** 本人定位只信任认证主体，不使用请求参数或会话中的用户实体快照。 */
    private SysUserInfo getCurrentUserFromDatabase() {
        SysUserInfo user = this.getOne(Wrappers.<SysUserInfo>lambdaQuery()
                .eq(SysUserInfo::getUserId, UserContextHolder.getUserId()));
        if (user == null) {
            throw new CheckException("此用户不存在，请联系管理员！");
        }
        return user;
    }

    public Boolean logout() {
        // 只注销当前令牌，不影响其他会话。
        StpUtil.logout();
        return true;
    }
}
