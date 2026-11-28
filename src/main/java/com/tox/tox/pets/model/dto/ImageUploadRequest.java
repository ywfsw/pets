package com.tox.tox.pets.model.dto;

/** 直传图片声明的 MIME 类型和文件大小（字节）。 */
public record ImageUploadRequest(String contentType, Long size) {
}
