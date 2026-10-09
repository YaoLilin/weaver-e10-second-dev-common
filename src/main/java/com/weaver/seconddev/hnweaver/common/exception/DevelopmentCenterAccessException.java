package com.weaver.seconddev.hnweaver.common.exception;

/** 开发中心访问被拒绝时的业务异常，允许接口向调用者展示拒绝原因。 */
public class DevelopmentCenterAccessException extends RuntimeException implements ApiExceptionMsgInterface {
    /**
     * 创建开发中心访问异常。
     * @param message 调用者可读的拒绝原因
     */
    public DevelopmentCenterAccessException(String message) {
        super(message);
    }
}
