package com.jiean.project.user.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;

/**
 * 口令摘要。
 *
 * <p>沿用原工程的「固定盐 + 三轮 MD5」，目的是让迁移期的现有账号仍能登录；
 * 盐值改为配置项，源码中不再出现任何个人标识。阶段 3 新建 SQLite 库时
 * 会替换为 BCrypt，届时本类整体重写、老库不参与迁移。
 *
 * @author ekko
 */
@Service
public class PasswordService {

    private final String salt;

    public PasswordService(@Value("${app.security.password-salt:zhongxiang-study-salt-v1}") String salt) {
        this.salt = salt;
    }

    /** 计算口令摘要，输出大写十六进制。 */
    public String encode(String raw) {
        String value = raw;
        for (int i = 0; i < 3; i++) {
            value = DigestUtils.md5DigestAsHex((salt + value + salt).getBytes(StandardCharsets.UTF_8))
                    .toUpperCase();
        }
        return value;
    }

    /** 比对明文与已存摘要；摘要为空时一律不通过。 */
    public boolean matches(String raw, String encoded) {
        return encoded != null && encoded.equals(encode(raw));
    }
}
