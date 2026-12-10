package com.jiean.project.user.dto;

import lombok.Data;

/**
 * 修改密码请求。
 *
 * @author ekko
 */
@Data
public class UpdatePasswordReq {

    private String oldPass;

    private String newPass;
}
