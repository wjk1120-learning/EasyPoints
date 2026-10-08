package com.yidian.easypoints.common.controller;

import com.yidian.easypoints.common.service.UploadStorage;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;

// 静态上传资源服务（GET /uploads/**，公开）：路径穿越防护 + 扩展名 content-type + 一年不可变缓存
// 不存在返回 404 {"message":"文件不存在"}（存量静态资源契约，保留旧结构不套 BaseResult）
@Slf4j
@RestController
@RequiredArgsConstructor
public class StaticUploadController {

    private final UploadStorage uploadStorage;

    // 读取上传文件（解析后必须仍在 uploads 根内）
    @GetMapping("/uploads/**")
    public ResponseEntity<byte[]> serve(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String relative = URLDecoder.decode(uri.substring("/uploads/".length()), StandardCharsets.UTF_8);
        return uploadStorage.resolveExisting(relative)
                .map(this::toResponse)
                .orElseGet(StaticUploadController::notFound);
    }

    // 文件字节 → 响应（按扩展名给 content-type；文件名含 uuid 内容不可变，可一年强缓存）
    private ResponseEntity<byte[]> toResponse(Path path) {
        try {
            return ResponseEntity.ok()
                    .contentType(mediaType(path.getFileName().toString()))
                    .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                    .body(Files.readAllBytes(path));
        } catch (IOException e) {
            log.error("静态文件读取失败: {}", e.getMessage());
            return notFound();
        }
    }

    // 404 文件不存在（旧版 {"message":...} 结构）
    private static ResponseEntity<byte[]> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"message\":\"文件不存在\"}".getBytes(StandardCharsets.UTF_8));
    }

    // 扩展名 → content-type（白名单外一律 octet-stream）
    private static MediaType mediaType(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String ext = dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        return switch (ext) {
            case "jpg", "jpeg" -> MediaType.IMAGE_JPEG;
            case "png" -> MediaType.IMAGE_PNG;
            case "webp" -> MediaType.parseMediaType("image/webp");
            case "gif" -> MediaType.IMAGE_GIF;
            default -> MediaType.APPLICATION_OCTET_STREAM;
        };
    }
}
