package com.fenglin.cloud.iam.service;

import java.util.List;
import java.util.Locale;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 口令强度基线（等保 CE-02/CE-03 的工程落地部分）：
 * 长度 ≥12、至少 3 类字符、不得包含账号名、拒绝常见弱口令。
 * 口令历史与 90 天强制更换由后续 P1 工作包补齐，这里先保证"设置即合规"。
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 12;
    private static final List<String> WEAK = List.of(
            "123456", "password", "qwerty", "admin123", "abc123", "111111",
            "admin@12345", "user@12345", "passw0rd", "iloveyou");

    private PasswordPolicy() {
    }

    /**
     * 校验相关数据，入参依次为username 入参、password 入参。
     *
     * @param username username 入参
     *
     * @param password password 入参
     */
    public static void validate(String username, String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw ApiException.badRequest("口令长度不得少于 " + MIN_LENGTH + " 位");
        }
        int classes = 0;
        if (password.chars().anyMatch(Character::isLowerCase)) {
            classes++;
        }
        if (password.chars().anyMatch(Character::isUpperCase)) {
            classes++;
        }
        if (password.chars().anyMatch(Character::isDigit)) {
            classes++;
        }
        if (password.chars().anyMatch(ch -> !Character.isLetterOrDigit(ch))) {
            classes++;
        }
        if (classes < 3) {
            throw ApiException.badRequest("口令需包含大写字母、小写字母、数字、特殊字符中的至少 3 类");
        }
        String lower = password.toLowerCase(Locale.ROOT);
        if (username != null && !username.isBlank()
                && lower.contains(username.toLowerCase(Locale.ROOT))) {
            throw ApiException.badRequest("口令不得包含账号名");
        }
        if (WEAK.contains(lower)) {
            throw ApiException.badRequest("口令命中弱口令库，请更换");
        }
    }
}
