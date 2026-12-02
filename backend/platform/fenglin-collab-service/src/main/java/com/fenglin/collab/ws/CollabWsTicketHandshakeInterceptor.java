package com.fenglin.collab.ws;

import com.fenglin.collab.service.DocService;
import com.fenglin.collab.support.TenantScope;
import com.fenglin.common.core.BizException;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

/**
 * 文档房间握手鉴权：校验一次性票据签名/有效期/文档绑定，再按票据内的租户与用户校验文档读权限。
 * 未携带、票据无效或无权访问直接拒绝握手，不建立 WebSocket 会话；不信任 query 中的任何身份参数。
 */
@Component
public class CollabWsTicketHandshakeInterceptor implements HandshakeInterceptor {

    public static final String ATTR_TENANT_ID = "fenglin.collab.ws.tenantId";
    public static final String ATTR_USER_ID = "fenglin.collab.ws.userId";
    public static final String ATTR_DOC_ID = "fenglin.collab.ws.docId";
    public static final String ATTR_CLIENT_TYPE = "fenglin.collab.ws.clientType";

    private static final String DOC_PATH_PREFIX = "/ws/collab/v1/docs/";

    private final CollabWsTicketService ticketService;
    private final DocService docService;

    public CollabWsTicketHandshakeInterceptor(CollabWsTicketService ticketService, DocService docService) {
        this.ticketService = ticketService;
        this.docService = docService;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        CollabWsTicketService.Identity identity = ticketService.verify(query(request, "ticket"));
        if (identity == null) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        String pathDocId = docIdFromPath(request.getURI().getPath());
        if (pathDocId == null || !pathDocId.equals(identity.docId())) {
            // 票据绑定文档，不能被拿到其它文档房间复用
            response.setStatusCode(HttpStatus.FORBIDDEN);
            return false;
        }
        try {
            TenantScope.call(identity.tenantId(), () -> {
                docService.assertReadable(identity.tenantId(), identity.userId(), identity.docId());
                return true;
            });
        } catch (BizException ex) {
            response.setStatusCode(HttpStatus.FORBIDDEN);
            return false;
        } catch (RuntimeException ex) {
            response.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
            return false;
        }
        attributes.put(ATTR_TENANT_ID, identity.tenantId());
        attributes.put(ATTR_USER_ID, identity.userId());
        attributes.put(ATTR_DOC_ID, identity.docId());
        attributes.put(ATTR_CLIENT_TYPE, identity.clientType());
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        // 无需处理
    }

    static String docIdFromPath(String path) {
        if (path == null || !path.startsWith(DOC_PATH_PREFIX)) {
            return null;
        }
        String docId = path.substring(DOC_PATH_PREFIX.length());
        int slash = docId.indexOf('/');
        if (slash >= 0) {
            docId = docId.substring(0, slash);
        }
        return docId.isBlank() ? null : docId;
    }

    private String query(ServerHttpRequest request, String name) {
        String query = request.getURI().getQuery();
        if (query == null) {
            return null;
        }
        for (String part : query.split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2 && pair[0].equals(name)) {
                return pair[1];
            }
        }
        return null;
    }
}
