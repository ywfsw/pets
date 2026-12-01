package com.tox.tox.pets.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.tox.tox.pets.exception.BusinessException;
import com.tox.tox.pets.model.dto.ImageUploadRequest;
import com.tox.tox.pets.model.dto.ImageUploadTicket;
import com.tox.tox.pets.service.R2ImageUploadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 媒体/文件上传接口
 */
@RestController
@RequestMapping("/api/media")
@Tag(name = "媒体管理", description = "文件上传相关接口")
public class MediaController {

    private final R2ImageUploadService imageUploadService;

    public MediaController(@Lazy R2ImageUploadService imageUploadService) {
        this.imageUploadService = imageUploadService;
    }

    /**
     * 为已登录用户签发短期有效的图片直传链接。
     */
    @PostMapping("/upload-ticket")
    @Operation(summary = "获取图片直传链接", description = "登录后签发 R2 图片上传链接")
    public ResponseEntity<ImageUploadTicket> createUploadTicket(@RequestBody ImageUploadRequest request) {
        if (!StpUtil.isLogin()) {
            throw new BusinessException(401, "请先登录后再上传图片");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(imageUploadService.createTicket(request));
    }
}
