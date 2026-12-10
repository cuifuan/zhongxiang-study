package com.jiean.project.user.controller;

import com.jiean.project.common.result.ResultBean;
import com.jiean.project.user.service.StpInterfaceImpl;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 前端启动时读取当前账号权限。
 *
 * <p>单机版权限固定，保留该接口是为了不修改前端既有的能力探测逻辑。
 *
 * @author ekko
 */
@RestController
@RequestMapping("/api/access")
public class AccessController {

    @GetMapping("/me")
    public ResultBean<Map<String, Object>> me() {
        return ResultBean.ok(Map.of("permissions", StpInterfaceImpl.LOCAL_PERMISSIONS));
    }
}
