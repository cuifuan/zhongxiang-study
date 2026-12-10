package com.jiean.project.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 本地账号。
 *
 * <p>单机版只需账号与口令，不再携带角色、部门、应用等授权字段。
 *
 * @author ekko
 */
@Data
@TableName(value = "sys_userinfo")
public class SysUserInfo implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;

    private String username;

    private String password;

    /** 业务编号，个人数据以此关联，创建后不再变更。 */
    private String userId;

    private String avatarUrl;

    private String phone;
}
