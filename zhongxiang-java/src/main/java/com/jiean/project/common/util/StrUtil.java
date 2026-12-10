package com.jiean.project.common.util;

import org.springframework.util.StringUtils;

public class StrUtil {

    public static boolean isBlank(String str){
        return !StringUtils.hasText(str);
    }

}
