package com.weaver.seconddev.hnweaver.common.devcenter.domain.dto;

import lombok.Value;

import java.util.List;

/**
 * 二次开发源码文件树节点。
 *
 * <p>树按源码文件路径逐级拆分：包名作为子树节点，源码文件作为包下面的叶子节点。
 *
 * @author 姚礼林
 */
@Value
public class DevelopmentSourceNodeDTO {
    /**
     * 节点名称：包节点为包名，叶子节点为源码文件名称
     */
    String name;

    /**
     * 节点路径：包节点为包路径，叶子节点为源码文件的相对路径
     */
    String path;

    /**
     * 是否为源码文件节点
     */
    boolean leaf;

    /**
     * 子节点，源码文件节点为空集合
     */
    List<DevelopmentSourceNodeDTO> children;
}
