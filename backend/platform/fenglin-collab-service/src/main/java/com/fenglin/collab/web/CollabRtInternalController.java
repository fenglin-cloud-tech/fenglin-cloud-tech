package com.fenglin.collab.web;

import com.fenglin.collab.service.DocService;
import com.fenglin.collab.support.RtActiveSessionService;
import com.fenglin.collab.web.dto.CollabDtos.RtDocView;
import com.fenglin.collab.web.dto.CollabDtos.RtSaveRequest;
import com.fenglin.collab.web.dto.CollabDtos.RtSaveResult;
import com.fenglin.collab.web.dto.CollabDtos.RtSessionRequest;
import com.fenglin.collab.web.dto.CollabDtos.RtStateSaveRequest;
import com.fenglin.collab.web.dto.CollabDtos.RtStateSaveResult;
import com.fenglin.collab.web.dto.CollabDtos.RtStateView;
import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * COL-07 二期：collab-rt 内部接口。只允许持有共享内部 token 的 collab-rt 调用，
 * 数据仍由 collab-service 加解密并受 RLS 约束；Node 侧不直连数据库、不持有加密密钥。
 *
 * <p>调用方必须传入已验签票据中的租户与用户；租户不接受浏览器直传。</p>
 */
@RestController
@RequestMapping("/internal/v1/collab/docs/{docId}/rt")
public class CollabRtInternalController {

    private final DocService docService;
    private final RtActiveSessionService activeSessionService;
    private final byte[] internalToken;

    public CollabRtInternalController(DocService docService,
                                      RtActiveSessionService activeSessionService,
                                      @Value("${fenglin.collab.rt-internal-token:}") String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalStateException(
                    "未配置 fenglin.collab.rt-internal-token；请通过环境变量 FENGLIN_RT_INTERNAL_TOKEN "
                            + "注入与 collab-rt 一致的内部调用令牌（本地开发请激活 dev profile）");
        }
        this.docService = docService;
        this.activeSessionService = activeSessionService;
        this.internalToken = token.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping("/load")
    public ApiResponse<RtDocView> load(
            @RequestHeader(value = "X-Rt-Internal-Token", required = false) String token,
            @RequestHeader(value = "X-Rt-Tenant-Id", required = false) Long tenantId,
            @PathVariable("docId") String docId) {
        requireInternal(token, tenantId);
        return ApiResponse.success(docService.loadRtDocument(tenantId, docId));
    }

    @PostMapping("/save")
    public ApiResponse<RtSaveResult> save(
            @RequestHeader(value = "X-Rt-Internal-Token", required = false) String token,
            @RequestHeader(value = "X-Rt-Tenant-Id", required = false) Long tenantId,
            @RequestHeader(value = "X-Rt-User-Id", required = false) Long userId,
            @PathVariable("docId") String docId,
            @RequestBody(required = false) RtSaveRequest request) {
        requireInternal(token, tenantId);
        if (userId == null) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "缺少 collab-rt 写入用户");
        }
        return ApiResponse.success(docService.saveRtDocument(tenantId, userId, docId,
                request == null ? null : request.content(),
                request == null ? null : request.contentFormat(),
                request == null ? null : request.title()));
    }

    /** collab-rt 加载 Yjs 状态：无状态时 state 为空，由 Node 按正文物化。 */
    @PostMapping("/state/load")
    public ApiResponse<RtStateView> loadState(
            @RequestHeader(value = "X-Rt-Internal-Token", required = false) String token,
            @RequestHeader(value = "X-Rt-Tenant-Id", required = false) Long tenantId,
            @PathVariable("docId") String docId) {
        requireInternal(token, tenantId);
        return ApiResponse.success(docService.loadRtState(tenantId, docId));
    }

    /** collab-rt 写回 Yjs 状态与增量；按票据用户复核 EDIT 权限。 */
    @PostMapping("/state/save")
    public ApiResponse<RtStateSaveResult> saveState(
            @RequestHeader(value = "X-Rt-Internal-Token", required = false) String token,
            @RequestHeader(value = "X-Rt-Tenant-Id", required = false) Long tenantId,
            @RequestHeader(value = "X-Rt-User-Id", required = false) Long userId,
            @PathVariable("docId") String docId,
            @RequestBody(required = false) RtStateSaveRequest request) {
        requireInternal(token, tenantId);
        if (userId == null) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "缺少 collab-rt 写入用户");
        }
        return ApiResponse.success(docService.saveRtState(tenantId, userId, docId,
                request == null ? null : request.state(),
                request == null ? null : request.update()));
    }

    /**
     * 活跃协同会话续期：collab-rt 房间内存在 EDITOR 时每 30 秒调用一次，
     * 写入带 TTL 的 Redis 标记；标记存在期间旧版整篇 PUT 会被拒绝。
     */
    @PostMapping("/session")
    public ApiResponse<Void> session(
            @RequestHeader(value = "X-Rt-Internal-Token", required = false) String token,
            @RequestHeader(value = "X-Rt-Tenant-Id", required = false) Long tenantId,
            @PathVariable("docId") String docId,
            @RequestBody(required = false) RtSessionRequest request) {
        requireInternal(token, tenantId);
        if (request == null || request.userId() == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "缺少实时协同会话用户");
        }
        activeSessionService.touch(tenantId, docId, request.userId(), request.ttlSeconds());
        return ApiResponse.success(null);
    }

    private void requireInternal(String token, Long tenantId) {
        if (token == null || !MessageDigest.isEqual(internalToken, token.getBytes(StandardCharsets.UTF_8))) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "内部调用令牌无效");
        }
        if (tenantId == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "缺少租户上下文");
        }
    }
}
