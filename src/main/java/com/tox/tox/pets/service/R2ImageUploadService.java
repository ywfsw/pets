package com.tox.tox.pets.service;

import com.tox.tox.pets.exception.BusinessException;
import com.tox.tox.pets.model.dto.ImageUploadRequest;
import com.tox.tox.pets.model.dto.ImageUploadTicket;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * 为指定大小和类型的宠物图片签发 R2 直传链接。
 */
@Service
@Lazy
public class R2ImageUploadService {

    private static final long MAX_BYTES = 10 * 1024 * 1024;
    private static final Duration UPLOAD_TTL = Duration.ofMinutes(5);
    private static final Map<String, String> IMAGE_EXTENSIONS = Map.of(
            "image/jpeg", ".jpg", "image/png", ".png", "image/webp", ".webp");

    private final String bucket;
    private final String publicOrigin;
    private final S3Presigner presigner;

    public R2ImageUploadService(@Value("${pets.r2.account-id}") String accountId,
                                @Value("${pets.r2.bucket}") String bucket,
                                @Value("${pets.r2.access-key-id}") String accessKeyId,
                                @Value("${pets.r2.secret-access-key}") String secretAccessKey,
                                @Value("${pets.r2.public-url}") String publicUrl) {
        this.bucket = bucket;
        if (accountId.isBlank() || bucket.isBlank() || accessKeyId.isBlank()
                || secretAccessKey.isBlank() || publicUrl.isBlank()) {
            publicOrigin = null;
            presigner = null;
            return;
        }

        URI origin = URI.create(publicUrl);
        if (!"https".equals(origin.getScheme()) || origin.getHost() == null || origin.getUserInfo() != null
                || origin.getRawQuery() != null || origin.getRawFragment() != null
                || !(origin.getPath().isEmpty() || "/".equals(origin.getPath()))) {
            throw new IllegalArgumentException("R2_PUBLIC_URL 必须是 HTTPS 图片域名");
        }
        publicOrigin = "https://" + origin.getRawAuthority();
        if (!accountId.matches("[a-f0-9]{32}")) {
            throw new IllegalArgumentException("R2_ACCOUNT_ID 格式错误");
        }

        presigner = S3Presigner.builder()
                .endpointOverride(URI.create("https://" + accountId + ".r2.cloudflarestorage.com"))
                .region(Region.of("auto"))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKeyId, secretAccessKey)))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).checksumValidationEnabled(false).build())
                .build();
    }

    /**
     * 生成限定对象键、类型和大小的上传链接，以及保存到业务记录中的公开地址。
     */
    public ImageUploadTicket createTicket(ImageUploadRequest request) {
        String extension = request.contentType() == null ? null : IMAGE_EXTENSIONS.get(request.contentType());
        if (extension == null) {
            throw new BusinessException("请选择 JPG、PNG 或 WebP 图片");
        }
        if (request.size() == null || request.size() <= 0 || request.size() > MAX_BYTES) {
            throw new BusinessException("图片大小必须在 1 字节到 10 MB 之间");
        }
        if (presigner == null) {
            throw new BusinessException(503, "图片上传服务尚未配置");
        }

        String objectKey = "pets/" + UUID.randomUUID() + extension;
        PutObjectRequest put = PutObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .contentType(request.contentType())
                .contentLength(request.size())
                .cacheControl("public, max-age=31536000, immutable")
                .build();
        var upload = presigner.presignPutObject(builder -> builder.signatureDuration(UPLOAD_TTL).putObjectRequest(put));
        return new ImageUploadTicket(upload.url().toString(), publicOrigin + "/" + objectKey, objectKey,
                Map.of("Content-Type", put.contentType(), "Cache-Control", put.cacheControl()));
    }

    /**
     * 释放签名客户端。
     */
    @PreDestroy
    public void close() {
        if (presigner != null) {
            presigner.close();
        }
    }
}
