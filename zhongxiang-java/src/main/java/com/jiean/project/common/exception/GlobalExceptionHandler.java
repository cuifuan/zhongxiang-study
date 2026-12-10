package com.jiean.project.common.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import com.jiean.project.common.result.ResultBean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 合并后唯一的异常响应边界。
 * @author ekko
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler {
    @Override
    protected org.springframework.http.ResponseEntity<Object> handleExceptionInternal(
            Exception exception, Object body, org.springframework.http.HttpHeaders headers,
            org.springframework.http.HttpStatusCode status, org.springframework.web.context.request.WebRequest request) {
        String message = "请求无法处理";
        if (exception instanceof org.springframework.web.server.ResponseStatusException explicit && explicit.getReason() != null) {
            message = explicit.getReason();
        } else if (status.value() == org.springframework.http.HttpStatus.BAD_REQUEST.value()) {
            message = "请求参数不正确";
        } else if (status.value() == org.springframework.http.HttpStatus.NOT_FOUND.value()) {
            message = "请求资源不存在";
        } else if (status.is5xxServerError()) {
            message = "系统异常";
        }
        ResultBean<String> result = ResultBean.error(message);
        if (status.value() == org.springframework.http.HttpStatus.UNAUTHORIZED.value()
                || status.value() == org.springframework.http.HttpStatus.FORBIDDEN.value()) {
            result.setCode(status.value());
        }
        return super.handleExceptionInternal(exception, result, headers, status, request);
    }

    /**
     * 处理空指针的异常
     */
    @ExceptionHandler(value = NullPointerException.class)
    public ResultBean<String> exceptionHandler(NullPointerException e) {
        log.error("发生空指针异常！位置:", e);
        return ResultBean.error("发生空指针异常！");
    }

    /*
     * desc: 处理自定义异常
     * date 11:04 2021/6/23
     * @author ekko
     **/
    @ExceptionHandler(value = CheckException.class)
    public ResultBean<String> exceptionHandler(CheckException e) {
        return ResultBean.error(e.getMessage());
    }

    @ExceptionHandler(value = Exception.class)
    public ResultBean<String> exceptionHandler(HttpServletRequest req, Exception ex) {
        log.error("请求的接口:{}", req.getRequestURI());
        log.error("---------------------- 全局异常捕获 ---------------------", ex);
        return ResultBean.error("系统异常");
    }

    @ExceptionHandler(value = NotLoginException.class)
    public ResultBean<String> NotLoginException(NotLoginException e) {
        ResultBean<String> resultBean = new ResultBean<>();
        resultBean.setCode(401);
        resultBean.setMsg("未登录或登录已失效！");
        return resultBean;
    }

    /**
     * 处理权限不足异常（@SaCheckPermission 校验失败）
     */
    @ExceptionHandler(value = NotPermissionException.class)
    public ResultBean<String> notPermissionException(NotPermissionException e) {
        ResultBean<String> resultBean = new ResultBean<>();
        resultBean.setCode(403);
        resultBean.setMsg("没有权限访问该功能！");
        return resultBean;
    }
}
