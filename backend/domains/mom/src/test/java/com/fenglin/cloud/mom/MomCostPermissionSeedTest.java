package com.fenglin.cloud.mom;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.mom.controller.MomController;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 制造成本核算权限契约：MomController 成本端点声明的 mom:cost:* 权限点必须已登记在 IAM 权限种子中，
 * 防止控制器加了权限点而 IAM 未落库导致生产环境无角色可用。
 */
class MomCostPermissionSeedTest {

    private static final Path IAM_MIGRATIONS =
            Path.of("../../../backend/platform/iam/src/main/resources/db/migration");

    private static final Pattern PERMISSION = Pattern.compile("'(mom:[a-z:]+[a-z])'");

    @Test
    void controllerDeclaresOnlyReadAndRunForCostEndpoints() {
        assertThat(costPermissionsOnController())
                .containsExactlyInAnyOrder("mom:cost:read", "mom:cost:run");
    }

    @Test
    void everyCostPermissionOnControllerIsSeededInIam() throws Exception {
        assertThat(Files.isDirectory(IAM_MIGRATIONS))
                .as("缺少 IAM 迁移目录：" + IAM_MIGRATIONS.toAbsolutePath()).isTrue();
        Set<String> seeded = seededMomPermissions();
        for (String code : costPermissionsOnController()) {
            assertThat(seeded).as("IAM 未登记成本权限点：" + code).contains(code);
        }
    }

    /** 反射收集 MomController 类级与方法级 @RequirePermission 中的 mom:cost:* 权限点。 */
    private Set<String> costPermissionsOnController() {
        Set<String> codes = new LinkedHashSet<>();
        RequirePermission typeLevel = MomController.class.getAnnotation(RequirePermission.class);
        if (typeLevel != null) {
            collect(typeLevel, codes);
        }
        for (Method method : MomController.class.getDeclaredMethods()) {
            RequirePermission annotation = method.getAnnotation(RequirePermission.class);
            if (annotation != null) {
                collect(annotation, codes);
            }
        }
        return codes;
    }

    private void collect(RequirePermission annotation, Set<String> codes) {
        for (String code : annotation.value()) {
            if (code.startsWith("mom:cost:")) {
                codes.add(code);
            }
        }
    }

    /** 汇总 IAM 全部版本化迁移中登记的 mom:* 权限点。 */
    private Set<String> seededMomPermissions() throws Exception {
        Set<String> codes = new LinkedHashSet<>();
        try (Stream<Path> files = Files.list(IAM_MIGRATIONS)) {
            List<Path> migrations = files
                    .filter(path -> path.getFileName().toString().matches("V\\d+__.*\\.sql"))
                    .toList();
            for (Path migration : migrations) {
                Matcher matcher = PERMISSION.matcher(
                        Files.readString(migration, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    codes.add(matcher.group(1));
                }
            }
        }
        return codes;
    }
}
