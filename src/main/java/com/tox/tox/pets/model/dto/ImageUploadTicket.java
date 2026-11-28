package com.tox.tox.pets.model.dto;

import java.util.Map;

/** 浏览器直传链接、对象地址、对象键和上传请求头。 */
public record ImageUploadTicket(String uploadUrl, String imageUrl, String objectKey, Map<String, String> headers) {
}
