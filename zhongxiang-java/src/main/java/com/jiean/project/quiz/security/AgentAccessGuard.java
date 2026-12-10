package com.jiean.project.quiz.security;

import com.jiean.project.quiz.constant.ReviewConstants;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * AI 复测接口的本机访问校验：只放行回环地址，配置了令牌时再校验请求头。
 *
 * <p>这些接口不走 Sa-Token 登录态，避免 AI 需要账号口令；安全边界收在本机回环与令牌两道。
 *
 * @author ekko
 */
@Component
public class AgentAccessGuard {
    private final String token;

    public AgentAccessGuard(@Value("${agent.review.token:}") String token) {
        this.token = token;
    }

    /** 校验调用来源；不通过时抛 403。 */
    public void check(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        if (!ReviewConstants.LOOPBACK_ADDRESSES.contains(remote)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "复测接口仅允许本机调用");
        }
        if (token == null || token.isBlank()) {
            return;
        }
        String given = request.getHeader(ReviewConstants.TOKEN_HEADER);
        if (!token.equals(given)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "复测接口令牌不正确");
        }
    }
}
