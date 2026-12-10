package com.jiean.project.user.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 登录返回：账号基础信息与登录令牌。
 *
 * @author ekko
 */
@Data
public class UserLoginVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Integer id;

    private String userId;

    private String username;

    private String avatarUrl;

    private String phone;

    private String token;
}
