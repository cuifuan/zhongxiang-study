package com.jiean.project.common.config;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.filter.SaServletFilter;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.jwt.StpLogicJwtForSimple;
import cn.dev33.satoken.router.SaHttpMethod;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jiean.project.common.result.ResultBean;
import com.jiean.project.common.util.ObjUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Sa-Token 认证与全局过滤。
 *
 * <p>与多业务版相比：白名单只保留登录、初始化与静态资源，不再放行测试与内部数据接口；
 * PUT 只放行翻题游标一条路径。
 *
 * @author ekko
 */
@Slf4j
@Configuration
public class SaTokenConfigure implements WebMvcConfigurer {

    private static final String[] SKIP_AUTH = new String[]{
            "/favicon.ico",
            "/api/user/login",
            "/api/user/init-status",
            "/api/user/init",
            "/api/system/version",
            "/index.html",
            "/assets/**",
            "/favicon*.svg",
            "/favicon.ico"
    };

    private final ObjectMapper objectMapper = ObjUtil.objectMapper();

    /** 注册 Sa-Token 注解拦截器，使 @SaCheckPermission 等注解鉴权生效。 */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor()).addPathPatterns("/**");
    }

    @Bean
    public SaServletFilter saServletFilter() {
        return new SaServletFilter()
                .addInclude("/**").addExclude(SKIP_AUTH)
                .setAuth(obj -> SaRouter.match("/api/**", "/api/user/login", StpUtil::checkLogin))
                .setError(e -> {
                    if (e instanceof NotLoginException || e instanceof NotPermissionException) {
                        log.debug("登录状态失效或权限不足");
                    } else {
                        log.error("Sa-Token异常处理!", e);
                    }
                    try {
                        ResultBean<String> authErr = new ResultBean<>();
                        if (e instanceof NotPermissionException) {
                            authErr.setCode(403);
                            authErr.setMsg("没有权限访问！");
                        } else if (e instanceof NotLoginException) {
                            authErr.setCode(401);
                            authErr.setMsg("未登录或登录已失效！");
                        } else {
                            authErr.setCode(500);
                            authErr.setMsg("系统异常");
                        }
                        SaHolder.getResponse().setHeader("Content-Type", "application/json;charset=UTF-8");
                        return objectMapper.writeValueAsString(authErr);
                    } catch (JsonProcessingException ex) {
                        log.error("{}", ex.getMessage());
                        return "{\"code\":500,\"msg\":\"系统异常\",\"data\":null}";
                    }
                })
                .setBeforeAuth(obj -> {
                    // 本地单机服务：只允许开发期前端地址跨域。
                    SaHolder.getResponse()
                            .setHeader("Access-Control-Allow-Origin", "http://127.0.0.1:5175, http://localhost:5175")
                            .setHeader("Access-Control-Allow-Methods", "POST, GET, PUT, OPTIONS, DELETE")
                            .setHeader("Access-Control-Max-Age", "3600")
                            .setHeader("Access-Control-Allow-Headers", "authtoken, content-type");

                    SaRouter.match(SaHttpMethod.OPTIONS)
                            .free(r -> log.debug("OPTIONS 预检请求，不做处理"))
                            .back();

                    // 禁用 PUT 以缓解 CVE-2025-55752，仅放行翻题游标。
                    SaRouter.match(SaHttpMethod.PUT)
                            .notMatch("/api/quiz/zhongxiang/sessions/*/cursor")
                            .free(r -> SaHolder.getResponse().setStatus(HttpStatus.METHOD_NOT_ALLOWED.value()))
                            .back();
                });
    }

    /** Sa-Token 整合 JWT（Simple 模式）。 */
    @Bean
    public StpLogic getStpLogicJwt() {
        return new StpLogicJwtForSimple();
    }
}
