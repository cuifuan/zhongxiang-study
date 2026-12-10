package com.jiean.project.common.web;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import java.io.IOException;

/**
 * 前端 history 路由回退：无扩展名的页面路径交给 index.html，API 与静态文件不接管。
 *
 * <p>只匹配不含点号的路径段，因此 {@code /assets/index-xxx.js}、favicon 等静态资源
 * 仍由 Spring Boot 默认的静态资源处理器响应；{@code /api/**} 则在控制器优先匹配，
 * 未命中的 API 在这里返回 404，不会吐出一整页 HTML。
 *
 * @author ekko
 */
@Controller
public class SpaForwardController {
    private static final String API_PREFIX = "/api/";
    private static final String FILES_PREFIX = "/files/";
    private static final String INDEX = "/index.html";

    @GetMapping({
        "/",
        "/{a:[^\\.]*}",
        "/{a:[^\\.]*}/{b:[^\\.]*}",
        "/{a:[^\\.]*}/{b:[^\\.]*}/{c:[^\\.]*}",
        "/{a:[^\\.]*}/{b:[^\\.]*}/{c:[^\\.]*}/{d:[^\\.]*}"
    })
    public void forward(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.startsWith(API_PREFIX) || path.startsWith(FILES_PREFIX)) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        RequestDispatcher dispatcher = request.getRequestDispatcher(INDEX);
        dispatcher.forward(request, response);
    }
}
