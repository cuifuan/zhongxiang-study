package com.jiean.project.quiz.constant;

/**
 * 本机刷题权限码。
 *
 * <p>单机版没有角色维护界面，权限码只用于 {@code @SaCheckPermission} 注解与
 * {@code StpInterfaceImpl} 的返回值保持一致；将来做多用户分权时在此扩展。
 *
 * @author ekko
 */
public final class QuizPermissions {

    /** 练习、题库查阅、题图读取。 */
    public static final String QUIZ_PRACTICE = "quiz:practice";

    /** 题库维护：新增题目、改解析、关联题图。 */
    public static final String QUIZ_MANAGE = "quiz:manage";

    private QuizPermissions() {
    }
}
