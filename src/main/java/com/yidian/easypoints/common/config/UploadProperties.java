package com.yidian.easypoints.common.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

// 上传配置（easypoints.upload）：本地磁盘存储 + 单文件大小上限
@Data
@ConfigurationProperties("easypoints.upload")
public class UploadProperties {

    // 上传根目录（相对路径按工作目录解析）
    private String dir = "./uploads";

    // 单文件大小上限（字节，默认 5MB；与 spring.servlet.multipart 同值双层限制）
    private long maxBytes = 5242880;
}
