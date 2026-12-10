package com.jiean.project;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * 软考中项本地刷题系统启动类。
 *
 * <p>只装配刷题相关模块：题库、练习、案例、助记词、词汇、用户与本地文件。
 * Mapper 扫描由 {@code MybatisPlusConfig} 统一声明，此处不重复。
 *
 * @author ekko
 */
@SpringBootApplication
@EnableTransactionManagement
@EnableConfigurationProperties
@ConfigurationPropertiesScan("com.jiean.project")
public class ZhongxiangApplication {

    public static void main(String[] args) {
        SpringApplication.run(ZhongxiangApplication.class, args);
    }
}
