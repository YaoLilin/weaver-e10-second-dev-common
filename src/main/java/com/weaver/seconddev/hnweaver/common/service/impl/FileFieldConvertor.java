package com.weaver.seconddev.hnweaver.common.service.impl;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;

import org.jetbrains.annotations.NotNull;
import org.springframework.stereotype.Component;

import com.weaver.common.form.dto.data.FormDataOptionDto;
import com.weaver.common.form.metadata.field.FormField;
import com.weaver.ebuilder.form.client.entity.data.EBDataReqDetailDto;
import com.weaver.seconddev.hnweaver.common.bean.FormFieldData;
import com.weaver.seconddev.hnweaver.common.exception.FieldConvertException;

import cn.hutool.core.text.CharSequenceUtil;
import lombok.extern.slf4j.Slf4j;

/**
 * @author 姚礼林
 * @desc 文件上传字段转换
 * @date 2025/9/18
 **/
@Slf4j
@Component("fileFieldConvertor")
public class FileFieldConvertor extends AbstractFileFieldConvertor {

    /**
     * 将字段数据转换为附件字段
     *
     * @param fieldData 字段数据
     * @param field     字段对象
     * @throws FieldConvertException 如果转换过程发生异常，如文件读取错误，则抛出此异常
     * @return 转换后的字段对象
     */
    @Override
    public EBDataReqDetailDto convert(FormFieldData fieldData, FormField field) throws FieldConvertException{
        EBDataReqDetailDto dto = new EBDataReqDetailDto(field.getId().toString(), fieldData.getValue());
        List<FormDataOptionDto> options;
        try {
            options = handleFileField(fieldData);
        } catch (IOException e) {
            log.error("处理文件类型字段异常，字段：{}", fieldData.getFieldName(), e);
            throw new FieldConvertException("处理文件类型字段异常：" + e.getMessage(), e);
        }
        dto.setDataOptions(options);
        return dto;
    }

    private static @NotNull List<FormDataOptionDto> handleFileField(FormFieldData fieldData) throws IOException {
        if (CharSequenceUtil.isBlank(fieldData.getFilePath())) {
            log.debug("该字段没有文件路径，字段：{}", fieldData.getFieldName());
            return Collections.emptyList();
        }
        Path path = Paths.get(fieldData.getFilePath());
        if (!Files.exists(path)) {
            path = resolveCaseInsensitivePath(path);
        }
        log.debug("转换附件字段，文件路径:{}", path);
        List<FormDataOptionDto> options = new AttachmentFileReader().read(path);
        log.info("附件读取完成，文件数量：{}", options.size());
        return options;
    }

    /**
     * 在父目录中查找与给定文件名大小写不匹配的实际文件路径<br>
     * 由于用户上传的文件名与实际存储在磁盘上的文件名可能存在大小写差异，
     * 该方法最多检查父目录中的1000个条目，进行大小写不敏感匹配来修正路径
     *
     * @param path 原始文件路径
     * @return 修正后的实际文件路径
     * @throws IOException 如果目录超限、遍历失败或找不到大小写不敏感匹配的文件
     */
    private static Path resolveCaseInsensitivePath(Path path) throws IOException {
        Path parent = path.getParent();
        if (parent == null || !Files.isDirectory(parent)) {
            throw new FileNotFoundException("该文件不存在，文件路径：" + path);
        }
        String fileName = path.getFileName().toString();
        try (Stream<Path> files = Files.list(parent)) {
            Iterator<Path> entries = files.iterator();
            int count = 0;
            while (entries.hasNext()) {
                if (++count > 1000) {
                    throw new IOException("大小写匹配目录条目数量超过限制：1000");
                }
                Path matched = entries.next();
                if (matched.getFileName().toString().equalsIgnoreCase(fileName)) {
                    log.debug("通过大小写不敏感匹配修正文件路径: {} -> {}", path, matched);
                    return matched;
                }
            }
            throw new FileNotFoundException("该文件不存在，文件路径：" + path);
        }
    }

}
