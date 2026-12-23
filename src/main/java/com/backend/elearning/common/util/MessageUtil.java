package com.backend.elearning.common.util;

import org.springframework.context.MessageSource;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.stereotype.Component;

@Component
public class MessageUtil {
    private static MessageSourceAccessor accessor;

    public MessageUtil(MessageSource messageSource) {
        MessageUtil.accessor = new MessageSourceAccessor(messageSource);
    }

    public static String getMessage(String code, Object... args) {
        return accessor.getMessage(code, args, code);
    }

    public static void setAccessor(MessageSourceAccessor accessor) {
        MessageUtil.accessor = accessor;
    }
}
