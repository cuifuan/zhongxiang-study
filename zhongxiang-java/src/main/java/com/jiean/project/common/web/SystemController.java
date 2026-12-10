package com.jiean.project.common.web;

import com.jiean.project.common.result.ResultBean;

import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 安装与更新脚本使用的只读版本探针。
 *
 * <p>只暴露三个版本号，不返回路径、账号或密钥；接口允许匿名访问，便于脚本在登录前判断
 * 服务是否就绪、题库是否匹配。
 *
 * @author ekko
 */
@RestController
@RequestMapping("/api/system")
@RequiredArgsConstructor
public class SystemController {
    private final JdbcTemplate jdbc;

    @Value("${app.program-version:dev}")
    private String programVersion;

    @GetMapping("/version")
    public ResultBean<Map<String, Object>> version() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("programVersion", programVersion);
        data.put("bankVersion", bankVersion());
        data.put("databaseSchemaVersion", schemaVersion());
        data.put("bankSchemaVersion", bankSchemaVersion());
        return ResultBean.ok(data);
    }

    private String bankVersion() {
        List<String> rows =
                jdbc.queryForList(
                        "SELECT value FROM bank.bank_meta WHERE key='bank_version'", String.class);
        return rows.isEmpty() ? "unknown" : rows.get(0);
    }

    private int schemaVersion() {
        Integer version =
                jdbc.queryForObject("SELECT COALESCE(MAX(version),0) FROM schema_version", Integer.class);
        return version == null ? 0 : version;
    }

    private int bankSchemaVersion() {
        Integer version = jdbc.queryForObject("PRAGMA bank.user_version", Integer.class);
        return version == null ? 0 : version;
    }
}
