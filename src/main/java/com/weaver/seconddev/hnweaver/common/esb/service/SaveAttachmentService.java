package com.weaver.seconddev.hnweaver.common.esb.service;

import com.weaver.eteams.file.client.file.FileData;
import com.weaver.file.ud.api.FileDownloadService;
import com.weaver.seconddev.hnweaver.common.esb.action.SaveAttachmentParam;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 使用系统下载服务读取附件，以流方式保存，支持覆盖或按序号重命名。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SaveAttachmentService {
    private final FileDownloadService downloadService;

    /**
     * 按输入顺序保存附件；失败时清理当前未完成文件，保留此前已保存文件。<br>
     * 覆盖模式先写临时文件，复制成功后才替换目标文件；同批同名附件以后写入的为准。
     * @param param 附件ID集合、服务器目标绝对目录和重名处理规则
     * 空数组或全部为空的ID集合不执行文件操作，直接返回空结果。
     * @return 跳过空ID后，与有效ID输入顺序一致的实际文件路径
     * @throws IOException 下载或写入文件失败
     * @throws IllegalArgumentException 参数、附件ID或原始文件名不合法
     */
    public List<String> save(SaveAttachmentParam param) throws IOException {
        List<Long> ids = validateIds(param);
        if (ids.isEmpty()) {
            return Collections.emptyList();
        }
        boolean overwrite = resolveOverwrite(param.getDuplicateRule());
        Path directory = Paths.get(param.getTargetPath()).normalize();
        if (!directory.isAbsolute()) {
            throw new IllegalArgumentException("文件存放路径必须为绝对目录路径");
        }
        Files.createDirectories(directory);
        Path realDirectory = directory.toRealPath();
        List<String> savedPaths = new ArrayList<>(ids.size());
        for (Long id : ids) {
            savedPaths.add(saveFile(id, realDirectory, overwrite).toString());
        }
        return savedPaths;
    }

    private List<Long> validateIds(SaveAttachmentParam param) {
        boolean invalidParam = param == null || param.getFileIds() == null
                || param.getTargetPath() == null || param.getTargetPath().trim().isEmpty();
        if (invalidParam) {
            throw new IllegalArgumentException("附件ID集合和文件存放路径不能为空");
        }
        List<Long> ids = new ArrayList<>(param.getFileIds().size());
        for (String id : param.getFileIds()) {
            boolean emptyId = id == null || id.trim().isEmpty();
            if (emptyId) {
                continue;
            }
            boolean invalidId = !id.matches("[0-9]+");
            if (invalidId) {
                throw new IllegalArgumentException("附件ID必须为正整数：" + id);
            }
            long value = Long.parseLong(id);
            if (value <= 0) {
                throw new IllegalArgumentException("附件ID必须为正整数：" + id);
            }
            ids.add(value);
        }
        return ids;
    }

    private boolean resolveOverwrite(String rule) {
        if (rule == null || "RENAME".equals(rule)) {
            return false;
        }
        if ("OVERWRITE".equals(rule)) {
            return true;
        }
        throw new IllegalArgumentException("重名处理规则 duplicateRule 仅支持OVERWRITE或RENAME");
    }

    private Path saveFile(Long id, Path directory, boolean overwrite) throws IOException {
        FileData data = downloadService.downloadFile(id);
        if (data == null) {
            throw new IOException("无法下载附件，附件ID：" + id);
        }
        try (InputStream input = data.getInputStream()) {
            if (input == null) {
                throw new IOException("无法获取附件文件流，附件ID：" + id);
            }
            if (data.getFileObj() == null) {
                throw new IOException("附件信息不存在，附件ID：" + id);
            }
            String name = data.getFileObj().getName();
            validateName(name);
            Path target = overwrite ? copyWithOverwrite(input, directory, name)
                    : copyWithoutOverwrite(input, directory, name);
            log.info("附件保存完成，附件ID：{}，保存路径：{}", id, target);
            return target;
        }
    }

    private void validateName(String name) {
        boolean invalidName = name == null || name.trim().isEmpty() || ".".equals(name) || "..".equals(name)
                || name.contains("/") || name.contains("\\") || name.indexOf('\0') >= 0;
        if (invalidName) {
            throw new IllegalArgumentException("附件文件名不合法：" + name);
        }
    }

    private Path copyWithOverwrite(InputStream input, Path directory, String name) throws IOException {
        Path target = directory.resolve(name);
        if (Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("目标路径为目录，不能覆盖：" + target);
        }
        Path temporary = Files.createTempFile(directory, ".attachment-", ".tmp");
        try {
            Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING);
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException exception) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupException) {
                exception.addSuppressed(cleanupException);
            }
            throw exception;
        }
        return target;
    }

    private Path copyWithoutOverwrite(InputStream input, Path directory, String name) throws IOException {
        for (int sequence = 0; sequence < Integer.MAX_VALUE; sequence++) {
            Path target = directory.resolve(numberedName(name, sequence));
            OutputStream output;
            try {
                output = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            } catch (FileAlreadyExistsException exception) {
                log.debug("目标文件已存在，尝试下一个序号：{}", target);
                continue;
            }
            try (OutputStream ownedOutput = output) {
                byte[] buffer = new byte[8192];
                int length;
                while ((length = input.read(buffer)) != -1) {
                    ownedOutput.write(buffer, 0, length);
                }
            } catch (IOException | RuntimeException exception) {
                try {
                    Files.deleteIfExists(target);
                } catch (IOException cleanupException) {
                    exception.addSuppressed(cleanupException);
                }
                throw exception;
            }
            return target;
        }
        throw new IOException("重名文件序号已耗尽：" + name);
    }

    private String numberedName(String name, int sequence) {
        if (sequence == 0) {
            return name;
        }
        int dot = name.lastIndexOf('.');
        if (dot <= 0) {
            return name + "(" + sequence + ")";
        }
        return name.substring(0, dot) + "(" + sequence + ")" + name.substring(dot);
    }
}
