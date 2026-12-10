package com.jiean.project.user.service;

import cn.dev33.satoken.stp.StpInterface;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 单机版权限来源。
 *
 * <p>用户数据不随产品分发，首个账号由使用者在初始化页自行创建，
 * 因此不再维护「角色—资源」授权链：登录即拥有本机全部功能权限。
 * 保留本实现是为了让 {@code @SaCheckPermission} 注解与前端权限查询继续工作，
 * 将来若要做多用户分权，只需在这里接回授权查询。
 *
 * @author ekko
 */
@Component
public class StpInterfaceImpl implements StpInterface {

    /** 本机全部业务权限。 */
    public static final List<String> LOCAL_PERMISSIONS = List.of("quiz:practice", "quiz:manage");

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        return LOCAL_PERMISSIONS;
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        return List.of("local-user");
    }
}
