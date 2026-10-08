package com.yidian.easypoints.common.service;

import com.yidian.easypoints.common.config.UploadProperties;
import com.yidian.easypoints.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

// 上传文件存储：仅图片，落本地磁盘 uploads/ 目录；提供静态读取时的目录穿越防护
// 存储路径契约：礼品封面 uploads/gifts/{giftId}/cover-{uuid}.{ext}；员工佐证 uploads/evidence/{employeeId}/{uuid}.{ext}
@Slf4j
@Component
@RequiredArgsConstructor
public class UploadStorage {

    // 允许的图片扩展名（与 content-type 校验双保险）
    private static final java.util.Set<String> ALLOWED_EXT = java.util.Set.of("jpg", "jpeg", "png", "webp", "gif");

    private final UploadProperties props;

    // 校验并存储礼品封面，返回相对 URL（/uploads/gifts/{giftId}/cover-{uuid}.{ext}）
    public String storeGiftCover(long giftId, MultipartFile file) {
        return store("gifts/" + giftId, "cover-", file);
    }

    // 校验并存储员工佐证图片，返回相对 URL（/uploads/evidence/{employeeId}/{uuid}.{ext}）
    public String storeEmployeeEvidence(long employeeId, MultipartFile file) {
        return store("evidence/" + employeeId, "", file);
    }

    // 校验文件：空→请选择图片文件；非图片 content-type→仅支持图片文件；扩展名→仅支持 jpg/png/webp/gif；超限→413 文件过大
    public void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("请选择图片文件");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw BusinessException.badRequest("仅支持图片文件");
        }
        String ext = extension(file.getOriginalFilename());
        if (ext == null || !ALLOWED_EXT.contains(ext)) {
            throw BusinessException.badRequest("仅支持 jpg/png/webp/gif");
        }
        if (file.getSize() > props.getMaxBytes()) {
            throw BusinessException.tooLarge("文件过大");
        }
    }

    // 静态读取解析：目录穿越防护（解析后必须仍在 uploads 根内），不存在返回 empty
    public Optional<Path> resolveExisting(String relativePath) {
        Path root = root();
        Path target = root.resolve(relativePath).normalize();
        if (!target.startsWith(root) || !Files.isRegularFile(target)) {
            return Optional.empty();
        }
        return Optional.of(target);
    }

    // 上传根目录（绝对化 + 归一化，供穿越判定用）
    public Path root() {
        return Paths.get(props.getDir()).toAbsolutePath().normalize();
    }

    // 存储到 {root}/{folder}/{prefix}{uuid}.{ext}，返回 /uploads/ 相对 URL（URL 与落盘路径由同一文件名推导，严格一致）
    private String store(String folder, String prefix, MultipartFile file) {
        validate(file);
        String ext = extension(file.getOriginalFilename());
        String fileName = prefix + UUID.randomUUID() + "." + ext;
        String url = "/uploads/" + folder + "/" + fileName;
        Path target = root().resolve(folder).resolve(fileName);
        try {
            Files.createDirectories(target.getParent());
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return url;
        } catch (IOException e) {
            log.error("上传文件落盘失败: {}", e.getMessage());
            throw BusinessException.internal("服务器错误");
        }
    }

    // 取小写扩展名（无扩展名返回 null）
    private String extension(String filename) {
        if (filename == null) {
            return null;
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return null;
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
