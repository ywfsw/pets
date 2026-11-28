package com.tox.tox.pets.service;

import com.tox.tox.pets.exception.BusinessException;
import com.tox.tox.pets.model.dto.ImageUploadRequest;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class R2ImageUploadServiceTest {

    private static final String ACCOUNT_ID = "0123456789abcdef0123456789abcdef";

    // 有效图片取得五分钟签名，签名绑定对象、类型、大小和缓存策略。
    @Test
    void signsUploadForSelectedImage() {
        var service = configuredService();
        try {
            var ticket = service.createTicket(new ImageUploadRequest("image/png", 4096L));
            URI url = URI.create(ticket.uploadUrl());
            assertEquals(ACCOUNT_ID + ".r2.cloudflarestorage.com", url.getHost());
            assertEquals("/pet-photos/" + ticket.objectKey(), url.getPath());
            assertTrue(ticket.objectKey().matches("pets/[0-9a-f-]{36}\\.png"));
            assertEquals("https://images.example/" + ticket.objectKey(), ticket.imageUrl());
            assertEquals("image/png", ticket.headers().get("Content-Type"));
            assertTrue(url.getQuery().contains("X-Amz-Expires=300"));
            assertTrue(url.getQuery().contains("X-Amz-SignedHeaders=cache-control;content-length;content-type;host"));
        } finally {
            service.close();
        }
    }

    // 禁止为不支持的图片类型、空文件或超过上限的文件签发链接。
    @Test
    void rejectsInvalidImages() {
        var service = configuredService();
        try {
            assertEquals(400, assertThrows(BusinessException.class,
                    () -> service.createTicket(new ImageUploadRequest("image/svg+xml", 10L))).getCode());
            assertEquals(400, assertThrows(BusinessException.class,
                    () -> service.createTicket(new ImageUploadRequest("image/webp", 0L))).getCode());
            assertEquals(400, assertThrows(BusinessException.class,
                    () -> service.createTicket(new ImageUploadRequest("image/jpeg", 10 * 1024 * 1024 + 1L))).getCode());
        } finally {
            service.close();
        }
    }

    // R2 尚未配置时上传接口返回明确的服务不可用错误。
    @Test
    void reportsMissingConfiguration() {
        var service = new R2ImageUploadService("", "", "", "", "");
        assertEquals(503, assertThrows(BusinessException.class,
                () -> service.createTicket(new ImageUploadRequest("image/jpeg", 1024L))).getCode());
    }

    private R2ImageUploadService configuredService() {
        return new R2ImageUploadService(ACCOUNT_ID, "pet-photos", "test-access-key", "test-secret-key", "https://images.example/");
    }
}
