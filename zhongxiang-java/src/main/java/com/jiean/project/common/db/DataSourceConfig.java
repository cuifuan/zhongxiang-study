package com.jiean.project.common.db;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ClassPathResource;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 组装 SQLite 数据源：personal-data.db 为主库，question-bank.db 以 {@code bank} 别名挂载。
 *
 * <p>挂载而不是合并，是为了让题库文件整体替换即可升级，个人数据文件永不被覆盖；
 * 两库同连接后仍可跨表 JOIN，mapper 里的关联查询不用拆成两段代码。
 *
 * @author ekko
 */
@Slf4j
@Configuration
public class DataSourceConfig {

    /** 代码仓库内随包发布的题库初始版本。 */
    private static final String BUNDLED_BANK = "bank/question-bank.db";

    @Bean
    @Primary
    public DataSource dataSource(AppPaths paths) {
        paths.ensureDirectories();
        ensureBankFile(paths.bankDb());

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:sqlite:" + paths.personalDb());
        config.setDriverClassName("org.sqlite.JDBC");
        config.setConnectionInitSql(attach(paths.bankDb()));
        config.setMaximumPoolSize(4);
        config.setMinimumIdle(1);
        config.setPoolName("zhongxiang-sqlite");
        HikariDataSource dataSource = new HikariDataSource(config);
        verifyBank(dataSource);
        return dataSource;
    }

    private void ensureBankFile(Path bank) {
        if (Files.exists(bank)) {
            return;
        }
        ClassPathResource bundled = new ClassPathResource(BUNDLED_BANK);
        if (!bundled.exists()) {
            throw new IllegalStateException(
                    "缺少题库文件：" + bank + "，且程序内没有随包题库 " + BUNDLED_BANK);
        }
        try (InputStream in = bundled.getInputStream()) {
            Files.createDirectories(bank.getParent());
            Files.copy(in, bank, StandardCopyOption.REPLACE_EXISTING);
            log.info("已从随包题库初始化：{}", bank);
        } catch (IOException e) {
            throw new IllegalStateException("复制随包题库失败：" + bank, e);
        }
    }

    private String attach(Path bank) {
        return "ATTACH DATABASE '" + bank.toAbsolutePath().toString().replace("'", "''") + "' AS bank";
    }

    private void verifyBank(HikariDataSource dataSource) {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rs =
                        statement.executeQuery(
                                "SELECT value FROM bank_meta WHERE key='bank_version'")) {
            if (!rs.next()) {
                throw new IllegalStateException("题库文件缺少 bank_meta.bank_version，请重新安装题库");
            }
            log.info("题库版本：{}", rs.getString(1));
        } catch (SQLException e) {
            throw new IllegalStateException("题库文件无法读取（可能损坏或不是本程序的题库）", e);
        }
    }
}
