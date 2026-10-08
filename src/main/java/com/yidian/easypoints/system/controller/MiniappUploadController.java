package com.yidian.easypoints.system.controller;

import com.yidian.easypoints.auth.annotation.CurrentEmployee;
import com.yidian.easypoints.auth.pojo.vo.EmployeeIdentity;
import com.yidian.easypoints.common.service.UploadStorage;
import com.yidian.easypoints.common.response.BaseResult;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

// 员工佐证图片上传（任务提交/积分申请/申诉的 evidenceImages 引用来源；各业务 ≤9 张校验在业务侧）
@RestController
@RequiredArgsConstructor
public class MiniappUploadController {

    private final UploadStorage uploadStorage;

    // 上传佐证图片（仅图片/≤5MB；存储 uploads/evidence/{employeeId}/{uuid}.{ext}）
    @PostMapping("/miniapp/uploads")
    public ResponseEntity<BaseResult<Map<String, String>>> upload(@CurrentEmployee EmployeeIdentity employee,
                                                                  @RequestParam("file") MultipartFile file) {
        String url = uploadStorage.storeEmployeeEvidence(employee.id(), file);
        return ResponseEntity.status(201).body(BaseResult.success(Map.of("url", url)));
    }
}
