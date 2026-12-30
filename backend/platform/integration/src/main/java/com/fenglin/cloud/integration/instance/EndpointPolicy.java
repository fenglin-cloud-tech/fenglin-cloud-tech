package com.fenglin.cloud.integration.instance;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.integration.config.IntegrationProperties;
import com.fenglin.cloud.integration.support.IntegrationErrors;

/**
 * 实例 endpoint 与 Webhook 地址的出站安全策略（设计 02 §4.2「出站管控」）。
 *
 * <ul>
 *   <li>实例：只允许 {@code https} / {@code jdbc:postgresql} / {@code sftp}；</li>
 *   <li>Webhook：只允许 {@code https}；</li>
 *   <li>禁止云元数据地址 169.254.169.254；内网保留段默认拒绝，{@code PRIVATE_VPC} 放行；</li>
 *   <li>配置了出口域名白名单时，主机必须命中白名单后缀（FL140107）。</li>
 * </ul>
 */
@Component
public class EndpointPolicy {

    private static final String METADATA_HOST = "169.254.169.254";
    private static final List<String> ALLOWED_SCHEMES = List.of("https", "jdbc:postgresql", "sftp");

    private final IntegrationProperties properties;

    public EndpointPolicy(IntegrationProperties properties) {
        this.properties = properties;
    }

    /**
     * 校验实例端点，入参依次为端点、档案。
     *
     * @param endpoint 端点
     *
     * @param networkProfile 档案
     */
    public void validateInstanceEndpoint(String endpoint, String networkProfile) {
        if (endpoint == null || endpoint.isBlank() || endpoint.length() > 500) {
            throw IntegrationErrors.invalidInstance("endpoint 必填且长度不超过 500");
        }
        String trimmed = endpoint.trim();
        String scheme = schemeOf(trimmed);
        boolean local = isLocalOrInsecure(trimmed);
        if ("http".equals(scheme)) {
            if (!(properties.getSecurity().isAllowInsecureLocalhost() && local)) {
                throw IntegrationErrors.invalidInstance(
                        "endpoint 仅允许 https / jdbc:postgresql / sftp（本地测试需显式开启 allow-insecure-localhost）");
            }
        } else if (!ALLOWED_SCHEMES.contains(scheme)) {
            throw IntegrationErrors.invalidInstance(
                    "endpoint 协议不允许：" + scheme + "，仅支持 https / jdbc:postgresql / sftp");
        }
        String host = hostOf(trimmed);
        checkHost(host, networkProfile, "endpoint");
        checkEgress(host);
    }

    /**
     * 校验回调，入参依次为url 入参。
     *
     * @param url url 入参
     */
    public void validateWebhookUrl(String url) {
        if (url == null || url.isBlank() || url.length() > 500) {
            throw IntegrationErrors.invalidInstance("Webhook url 必填且长度不超过 500");
        }
        URI uri = parse(url.trim());
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        boolean local = isLoopback(uri.getHost());
        if ("http".equals(scheme)) {
            if (!(properties.getSecurity().isAllowInsecureLocalhost() && local)) {
                throw IntegrationErrors.invalidInstance("Webhook 仅允许 https（本地测试需显式开启）");
            }
        } else if (!"https".equals(scheme)) {
            throw IntegrationErrors.invalidInstance("Webhook 仅允许 https");
        }
        checkHost(uri.getHost(), "PUBLIC", "Webhook");
        checkEgress(uri.getHost());
    }

    private void checkHost(String host, String networkProfile, String label) {
        if (host == null || host.isBlank()) {
            throw IntegrationErrors.invalidInstance(label + " 缺少主机名");
        }
        if (METADATA_HOST.equals(host)) {
            throw IntegrationErrors.egressDenied("禁止访问云元数据地址：" + METADATA_HOST);
        }
        boolean privateVpc = "PRIVATE_VPC".equalsIgnoreCase(networkProfile);
        if (isPrivate(host) && !privateVpc) {
            if (!(properties.getSecurity().isAllowInsecureLocalhost() && isLoopback(host))) {
                throw IntegrationErrors.egressDenied(
                        "内网保留段地址仅允许在 PRIVATE_VPC 网络档位下访问：" + host);
            }
        }
    }

    private void checkEgress(String host) {
        String allowlist = properties.getSecurity().getEgressAllowlist();
        if (allowlist == null || allowlist.isBlank()) {
            return;
        }
        boolean matched = Arrays.stream(allowlist.split(","))
                .map(String::trim).filter(item -> !item.isEmpty())
                .anyMatch(item -> host.equalsIgnoreCase(item)
                        || host.toLowerCase().endsWith("." + item.toLowerCase()));
        if (!matched) {
            throw IntegrationErrors.egressDenied("出口域名不在白名单：" + host);
        }
    }

    private static boolean isPrivate(String host) {
        if (isLoopback(host)) {
            return true;
        }
        try {
            InetAddress address = InetAddress.getByName(host);
            return address.isSiteLocalAddress() || address.isLinkLocalAddress()
                    || address.isLoopbackAddress();
        } catch (UnknownHostException ex) {
            // 无法解析时交由运行时探测，不在此处误杀域名
            return false;
        }
    }

    private static boolean isLoopback(String host) {
        return host != null && ("localhost".equalsIgnoreCase(host)
                || "127.0.0.1".equals(host) || "::1".equals(host) || "0:0:0:0:0:0:0:1".equals(host));
    }

    private static boolean isLocalOrInsecure(String endpoint) {
        return isLoopback(hostOf(endpoint));
    }

    private static String schemeOf(String endpoint) {
        if (endpoint.toLowerCase().startsWith("jdbc:postgresql:")) {
            return "jdbc:postgresql";
        }
        int index = endpoint.indexOf("://");
        return index <= 0 ? "" : endpoint.substring(0, index).toLowerCase();
    }

    private static String hostOf(String endpoint) {
        String value = endpoint;
        if (value.toLowerCase().startsWith("jdbc:postgresql://")) {
            value = "https://" + value.substring("jdbc:postgresql://".length());
        } else if (value.toLowerCase().startsWith("sftp://")) {
            value = "https://" + value.substring("sftp://".length());
        }
        try {
            URI uri = new URI(value);
            if (uri.getHost() != null) {
                return uri.getHost();
            }
        } catch (URISyntaxException ignored) {
            // 落到手动解析
        }
        int start = value.indexOf("://");
        if (start < 0) {
            return null;
        }
        String rest = value.substring(start + 3);
        int end = rest.length();
        for (char delimiter : new char[]{':', '/', '?', '#'}) {
            int index = rest.indexOf(delimiter);
            if (index >= 0 && index < end) {
                end = index;
            }
        }
        String host = rest.substring(0, end);
        int at = host.indexOf('@');
        return at >= 0 ? host.substring(at + 1) : host;
    }

    private static URI parse(String url) {
        try {
            return new URI(url);
        } catch (URISyntaxException ex) {
            throw IntegrationErrors.invalidInstance("URL 格式非法：" + url);
        }
    }
}
