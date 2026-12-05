package com.fenglin.auth.web.dto;

/**
 * COL-21：内部批量查询用户展示信息，供云协在线成员等场景使用。
 * 只返回昵称/姓名与头像，不携带手机号、邮箱等敏感字段。
 */
public record PrincipalProfilePayload(long userId, String displayName, String avatarUrl) {
}
