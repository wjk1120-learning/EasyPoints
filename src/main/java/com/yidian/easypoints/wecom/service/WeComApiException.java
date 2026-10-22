package com.yidian.easypoints.wecom.service;

import com.yidian.easypoints.common.exception.BusinessException;
import lombok.Getter;

// 企微 API 错误：在 BusinessException(502) 基础上携带 errcode，供调用方做 token 失效自动重试判定
@Getter
public class WeComApiException extends BusinessException {

    // 企微原始错误码（40014/42001/60020 等判定见 WeComErrcodeHints.isTokenInvalid）
    private final int errcode;

    public WeComApiException(int errcode, String msg) {
        super(502, msg);
        this.errcode = errcode;
    }
}
