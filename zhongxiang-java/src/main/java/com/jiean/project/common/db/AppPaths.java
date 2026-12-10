package com.jiean.project.common.db;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * 解析运行时数据目录。
 *
 * <p>数据目录与程序目录彻底分离：题库和个人数据都放在用户数据目录下，删掉程序不影响成绩。
 * 默认位置：macOS {@code ~/Library/Application Support/ZhongxiangStudy}，
 * Windows {@code %APPDATA%\ZhongxiangStudy}，Linux {@code ${XDG_DATA_HOME:-~/.local/share}/ZhongxiangStudy}。
 * 可用 {@code ZX_DATA_DIR} 或 {@code app.data-dir} 覆盖。
 *
 * @author ekko
 */
@Component
public class AppPaths {

    private final Path root;

    public AppPaths(@Value("${app.data-dir:}") String override) {
        this.root = resolve(override);
    }

    public Path root() {
        return root;
    }

    public Path bankDb() {
        return root.resolve("question-bank.db");
    }

    public Path personalDb() {
        return root.resolve("personal-data.db");
    }

    public Path files() {
        return root.resolve("files");
    }

    public Path backups() {
        return root.resolve("backups");
    }

    /** 创建全部目录；启动时调用一次。 */
    public void ensureDirectories() {
        try {
            Files.createDirectories(root);
            Files.createDirectories(files());
            Files.createDirectories(backups());
        } catch (IOException e) {
            throw new IllegalStateException("无法创建数据目录：" + root, e);
        }
    }

    private static Path resolve(String override) {
        if (override != null && !override.isBlank()) {
            return Path.of(override.trim()).toAbsolutePath().normalize();
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        Path home = Path.of(System.getProperty("user.home"));
        if (os.contains("mac")) {
            return home.resolve("Library/Application Support/ZhongxiangStudy");
        }
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            return appData == null || appData.isBlank()
                    ? home.resolve("AppData/Roaming/ZhongxiangStudy")
                    : Path.of(appData, "ZhongxiangStudy");
        }
        String xdgData = System.getenv("XDG_DATA_HOME");
        Path dataHome =
                xdgData == null || xdgData.isBlank()
                        ? home.resolve(".local/share")
                        : Path.of(xdgData);
        return dataHome.resolve("ZhongxiangStudy");
    }
}
