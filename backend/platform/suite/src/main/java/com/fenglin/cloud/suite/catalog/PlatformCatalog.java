package com.fenglin.cloud.suite.catalog;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 平台目录快照：业务单元、权限码、角色码。
 *
 * <p>导入期依赖闭合与越权校验必须对照平台目录，否则套件可以自造单元/权限点（设计 01 §4.2）。
 * 快照随平台版本发布同步（来源见资源文件头部注释），避免套件服务跨库直连 IAM。</p>
 */
@Component
public class PlatformCatalog {

    private final Set<String> units;
    private final Set<String> permissions;
    private final Set<String> roles;

    public PlatformCatalog(@Value("${fl.suite.allowed-role-codes:}") String extraRoleCodes) {
        this.units = load("suite/platform-units.txt");
        this.permissions = load("suite/permission-catalog.txt");
        Set<String> roleSet = new LinkedHashSet<>(load("suite/role-catalog.txt"));
        if (extraRoleCodes != null && !extraRoleCodes.isBlank()) {
            for (String code : extraRoleCodes.split(",")) {
                if (!code.isBlank()) {
                    roleSet.add(code.trim().toUpperCase(Locale.ROOT));
                }
            }
        }
        this.roles = Set.copyOf(roleSet);
    }

    public boolean hasUnit(String unitCode) {
        return unitCode != null && units.contains(unitCode.trim());
    }

    /** 权限码必须已在平台登记；套件不得新增权限点。 */
    public boolean hasPermission(String permissionCode) {
        return permissionCode != null && permissions.contains(permissionCode.trim());
    }

    public boolean hasRole(String roleCode) {
        return roleCode != null && roles.contains(roleCode.trim().toUpperCase(Locale.ROOT));
    }

    public Set<String> units() {
        return units;
    }

    public Set<String> permissions() {
        return permissions;
    }

    public Set<String> roles() {
        return roles;
    }

    private static Set<String> load(String resource) {
        ClassPathResource file = new ClassPathResource(resource);
        if (!file.exists()) {
            return Set.of();
        }
        Set<String> values = new LinkedHashSet<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                    values.add(trimmed);
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("读取平台目录快照失败：" + resource, ex);
        }
        return Set.copyOf(values);
    }
}
