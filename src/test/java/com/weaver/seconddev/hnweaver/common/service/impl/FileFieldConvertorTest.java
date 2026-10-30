package com.weaver.seconddev.hnweaver.common.service.impl;

import com.weaver.common.form.metadata.field.FormField;
import com.weaver.ebuilder.form.client.entity.data.EBDataReqDetailDto;
import com.weaver.seconddev.hnweaver.common.bean.FormFieldData;
import com.weaver.seconddev.hnweaver.common.exception.FieldConvertException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 验证字段转换入口沿用大小写解析并对超限附件返回具体异常。 */
class FileFieldConvertorTest {
    @TempDir
    Path directory;

    @Test
    @DisplayName("正常附件保持文件名和字节内容")
    void shouldConvertFile() throws IOException {
        Path file = Files.write(directory.resolve("test.txt"), new byte[]{1, 2});
        EBDataReqDetailDto result = convert(file);
        assertEquals(1, result.getDataOptions().size());
        assertArrayEquals(new byte[]{1, 2}, result.getDataOptions().get(0).getFileByte());
        assertEquals("test.txt", result.getDataOptions().get(0).getContent());
    }

    @Test
    @DisplayName("读取前拒绝超过20MiB的文件并保留异常原因")
    void shouldRejectOversizedFile() throws IOException {
        Path file = directory.resolve("large.bin");
        try (RandomAccessFile output = new RandomAccessFile(file.toFile(), "rw")) {
            output.setLength(20L * 1024 * 1024 + 1);
        }
        FieldConvertException exception = assertThrows(FieldConvertException.class, () -> convert(file));
        assertInstanceOf(IOException.class, exception.getCause());
    }

    private EBDataReqDetailDto convert(Path file) {
        FormField field = mock(FormField.class);
        when(field.getId()).thenReturn(1L);
        FormFieldData data = new FormFieldData("attachment", "");
        data.setFilePath(file.toString());
        return new FileFieldConvertor().convert(data, field);
    }
}
