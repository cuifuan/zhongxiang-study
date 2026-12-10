package com.jiean.project.common.db;

import com.jiean.project.files.config.StorageProperties;
import com.jiean.project.files.storage.ObjectStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * 启动时的库结构与题库素材准备。
 *
 * <p>只做三件事：把个人库升到最新结构、把题库自带的图片落到本地存储、报告版本。
 * 任何一步失败都直接终止启动，避免半初始化状态被当成正常使用。
 *
 * @author ekko
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DatabaseBootstrap implements ApplicationRunner {

    /** 当前程序要求的个人库结构版本；新增迁移脚本时同步递增。 */
    public static final int PERSONAL_SCHEMA_VERSION = 1;

    private static final String SYSTEM_OWNER = "__SYSTEM__";

    private final JdbcTemplate jdbc;
    private final AppPaths paths;
    private final ObjectStorage storage;
    private final StorageProperties storageProperties;

    @Override
    public void run(ApplicationArguments args) {
        migratePersonal();
        installBankFigures();
        log.info("个人数据目录：{}", paths.root());
    }

    private void migratePersonal() {
        jdbc.execute(
                "CREATE TABLE IF NOT EXISTS schema_version ("
                        + "version INTEGER PRIMARY KEY, applied_at TEXT NOT NULL DEFAULT"
                        + " (strftime('%Y-%m-%dT%H:%M:%SZ','now')))");
        Integer version =
                jdbc.queryForObject(
                        "SELECT coalesce(max(version),0) FROM schema_version", Integer.class);
        if (version != null && version >= PERSONAL_SCHEMA_VERSION) {
            return;
        }
        if (version != null && version > 0) {
            throw new IllegalStateException(
                    "个人数据由更新版本的程序创建（结构 " + version + "），请升级程序后再使用");
        }
        String ddl = read("db/personal/V1__init.sql");
        for (String statement : ddl.split(";")) {
            String sql = statement.strip();
            if (!sql.isEmpty()) {
                jdbc.execute(sql);
            }
        }
        jdbc.update("INSERT INTO schema_version(version) VALUES(?)", PERSONAL_SCHEMA_VERSION);
        log.info("个人库已初始化到结构版本 {}", PERSONAL_SCHEMA_VERSION);
    }

    /** 题库里的题图按 file_key 落地到本地存储，并补一条 sys_file 元数据；已存在则跳过。 */
    private void installBankFigures() {
        List<Map<String, Object>> figures =
                jdbc.queryForList(
                        "SELECT f.file_key,f.sha256,f.content_type,f.caption FROM quiz_question_figure f"
                                + " LEFT JOIN sys_file s ON s.object_key=f.file_key"
                                + " WHERE s.id IS NULL");
        for (Map<String, Object> figure : figures) {
            String key = (String) figure.get("file_key");
            ClassPathResource resource = new ClassPathResource(key);
            if (!resource.exists()) {
                log.warn("题图素材缺失，跳过：{}", key);
                continue;
            }
            byte[] bytes;
            try (InputStream in = resource.getInputStream()) {
                bytes = in.readAllBytes();
            } catch (IOException e) {
                throw new IllegalStateException("读取题库图片失败：" + key, e);
            }
            String expected = (String) figure.get("sha256");
            String actual = sha256(bytes);
            if (expected != null && !expected.equalsIgnoreCase(actual)) {
                throw new IllegalStateException("题库图片校验失败：" + key);
            }
            String type = (String) figure.get("content_type");
            String contentType = type == null || type.isBlank() ? "image/png" : type;
            storage.put(storageProperties.getBucket(), key, bytes, contentType);
            String name = key.substring(key.lastIndexOf('/') + 1);
            jdbc.update(
                    "INSERT INTO sys_file(storage_type,bucket,object_key,original_name,content_type,"
                            + "size_bytes,sha256,created_by,created_at)"
                            + " VALUES('local',?,?,?,?,?,?,?,strftime('%Y-%m-%dT%H:%M:%SZ','now'))",
                    storageProperties.getBucket(),
                    key,
                    name,
                    contentType,
                    bytes.length,
                    actual,
                    SYSTEM_OWNER);
            log.info("已安装题库图片：{}", key);
        }
    }

    private String read(String resource) {
        try (InputStream in = new ClassPathResource(resource).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("缺少内置脚本：" + resource, e);
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
