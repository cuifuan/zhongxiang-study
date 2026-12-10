package com.jiean.project.files.config;

import com.jiean.project.common.db.AppPaths;
import lombok.Data;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

/**
 * 本地文件存储配置。
 *
 * <p>单机版不再依赖 S3 或七牛：所有附件与题图落在用户数据目录下。
 * 根目录留空时取 {@code <data-dir>}，实际对象路径为 {@code <root>/<bucket>/<key>}。
 *
 * @author ekko
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.storage")
public class StorageProperties {

    @Autowired
    private AppPaths paths;

    /** 存储根目录；为空时使用用户数据目录。 */
    private String root = "";

    /** 逻辑桶名，实际对应根目录下的同名子目录。 */
    private String bucket = "files";

    public Path resolvedRoot() {
        if (root == null || root.isBlank()) {
            return paths.root();
        }
        return Path.of(root);
    }
}
