package com.weaver.seconddev.hnweaver.common.devcenter.domain.dto;

import lombok.Value;

/**
 * 二次开发源码文件内容。
 *
 * @author 姚礼林
 */
@Value
public class DevelopmentSourceFileDTO {
    /**
     * 源码文件相对路径
     */
    String path;

    /**
     * 源码文件内容
     */
    String content;
}
