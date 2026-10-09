package com.weaver.seconddev.hnweaver.common.devcenter.domain.dto;

import lombok.Value;

/**
 * 二次开发文档详情。
 *
 * @author 姚礼林
 */
@Value
public class DevelopmentDocumentDTO {
    String projectId;
    String projectName;
    String content;
}
