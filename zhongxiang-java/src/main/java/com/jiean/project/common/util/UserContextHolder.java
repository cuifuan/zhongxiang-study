package com.jiean.project.common.util;


import cn.dev33.satoken.stp.StpUtil;
import com.jiean.project.user.entity.SysUserInfo;

/**
 * 用户信息上下文
 *
 * @author ekko
 * date: 2024/7/10 下午4:48
 */
public class UserContextHolder {

    public final static String USER_KEY = "x-plus-user";

    public static SysUserInfo getUserInfo() {
        return (SysUserInfo) StpUtil.getSession().get(USER_KEY);
    }

    /**
     * 获取上下文用户编号
     */
    public static String getUserId() {
        return StpUtil.getLoginIdAsString();
    }

}
