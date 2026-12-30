package com.fenglin.cloud.arch;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 架构约束测试：把《丰麟云创 SaaS 全生命周期标准化开发执行手册》第 1 章的分层与第 3 章的包名规范
 * 固化为可执行断言，违反即构建失败。
 *
 * <p>导入方式：直接从各模块 {@code target/classes} 读取字节码，不依赖任何业务模块的 jar，
 * 因此本模块必须位于父 POM 的 modules 列表末尾（此前所有模块已编译）。</p>
 */
class ArchitectureTest {

    private static final Path REPO_ROOT = Paths.get(System.getProperty("user.dir"))
            .resolve("../../..").normalize();

    private static final String PLATFORM_PREFIX = "backend/platform/";

    private static final String DOMAIN_PREFIX = "backend/domains/";

    private static final Pattern PACKAGE_PATTERN = Pattern.compile("^com\\.fenglin\\.cloud(\\.[a-z][a-z0-9]*)+$");

    private static final Pattern TYPE_NAME_PATTERN = Pattern.compile("^[A-Z][A-Za-z0-9]*$");

    private static JavaClasses allClasses;

    /** 模块目录名（如 backend/platform/common）→ 该模块包含的包名。 */
    private static Map<String, Set<String>> modulePackages;

    @BeforeAll
    static void importClasses() throws IOException {
        ClassFileImporter importer = new ClassFileImporter();
        List<Path> dirs = moduleClassDirectories();
        modulePackages = new LinkedHashMap<>();
        for (Path moduleDir : dirs) {
            JavaClasses imported = importer.importPath(moduleDir);
            if (imported.isEmpty()) {
                continue;
            }
            String key = REPO_ROOT.relativize(moduleDir.getParent().getParent()).toString();
            modulePackages.computeIfAbsent(key, k -> new LinkedHashSet<>()).addAll(
                    imported.stream().map(JavaClass::getPackageName).collect(Collectors.toSet()));
        }
        allClasses = importer.importPaths(dirs);
        assertTrue(allClasses.size() > 1000,
                "导入类数量异常（" + allClasses.size() + "），请确认本模块在 modules 列表末尾构建");
    }

    private static List<Path> moduleClassDirectories() throws IOException {
        List<Path> dirs = new ArrayList<>();
        for (String layer : List.of("platform", "domains")) {
            Path layerDir = REPO_ROOT.resolve("backend").resolve(layer);
            if (!Files.isDirectory(layerDir)) {
                continue;
            }
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(layerDir)) {
                for (Path module : stream) {
                    Path classes = module.resolve("target/classes");
                    if (Files.isDirectory(classes)) {
                        dirs.add(classes);
                    }
                }
            }
        }
        return dirs;
    }

    /** 包名必须为 com.fenglin.cloud.业务模块.子模块，全小写、无下划线、不得出现拼音缩写式命名。 */
    @Test
    void packageNamesMustFollowStandard() {
        List<String> violations = allClasses.stream()
                .map(JavaClass::getPackageName)
                .distinct()
                .filter(name -> !PACKAGE_PATTERN.matcher(name).matches())
                .sorted()
                .collect(Collectors.toList());
        assertEquals(List.of(), violations, "包名不符合 com.fenglin.cloud.<module>... 规范");
    }

    /** 类名必须为大驼峰且不含下划线。 */
    @Test
    void typeNamesMustBeUpperCamelCase() {
        List<String> violations = allClasses.stream()
                .filter(javaClass -> !javaClass.isAnonymousClass() && !javaClass.isLocalClass())
                .map(JavaClass::getSimpleName)
                .filter(name -> !TYPE_NAME_PATTERN.matcher(name).matches())
                .sorted()
                .collect(Collectors.toList());
        assertEquals(List.of(), violations, "类名不符合大驼峰规范");
    }

    /** 所有生产类必须位于 com.fenglin.cloud 命名空间，禁止默认包或其它前缀。 */
    @Test
    void allClassesMustResideInFenglinCloudNamespace() {
        classes().should().resideInAPackage("com.fenglin.cloud..").check(allClasses);
    }

    /** 中台层不得反向依赖业务域：platform/* 只能依赖 common 等中台能力。 */
    @Test
    void platformMustNotDependOnDomains() {
        Set<String> platformPackages = packagesOfLayer(PLATFORM_PREFIX);
        Set<String> domainPackages = packagesOfLayer(DOMAIN_PREFIX);
        assertFalse(platformPackages.isEmpty(), "未识别到 platform 层包名");
        assertFalse(domainPackages.isEmpty(), "未识别到 domains 层包名");
        noClasses()
                .that().resideInAnyPackage(toPackagePatterns(platformPackages))
                .should().dependOnClassesThat().resideInAnyPackage(toPackagePatterns(domainPackages))
                .check(allClasses);
    }

    /** 业务域之间不得直接编译期依赖，跨域协作必须走事件总线或开放 API。 */
    @Test
    void domainsMustNotDependOnEachOther() {
        for (Map.Entry<String, Set<String>> entry : modulePackages.entrySet()) {
            if (!entry.getKey().startsWith(DOMAIN_PREFIX)) {
                continue;
            }
            Set<String> otherDomains = modulePackages.entrySet().stream()
                    .filter(other -> other.getKey().startsWith(DOMAIN_PREFIX))
                    .filter(other -> !other.getKey().equals(entry.getKey()))
                    .flatMap(other -> other.getValue().stream())
                    .collect(Collectors.toSet());
            if (otherDomains.isEmpty()) {
                continue;
            }
            noClasses()
                    .that().resideInAnyPackage(toPackagePatterns(entry.getValue()))
                    .should().dependOnClassesThat().resideInAnyPackage(toPackagePatterns(otherDomains))
                    .because("跨域依赖会破坏域自治，应改为事件或开放 API")
                    .check(allClasses);
        }
    }

    /** 控制器必须以 @RestController 暴露，避免出现无注解的“伪控制器”。 */
    @Test
    void controllersMustBeAnnotatedWithRestController() {
        classes()
                .that().haveSimpleNameEndingWith("Controller")
                .and().resideInAPackage("com.fenglin.cloud..")
                .should().beAnnotatedWith(RestController.class)
                .check(allClasses);
    }

    /** 统一日志门面：禁止 System.out/System.err 直接输出。 */
    @Test
    void systemOutMustNotBeUsed() {
        noClasses().should().accessField(System.class, "out").check(allClasses);
        noClasses().should().accessField(System.class, "err").check(allClasses);
    }

    /** 统一日志门面：禁止 JUL 与 Commons Logging，只允许 SLF4J。 */
    @Test
    void onlySlf4jFacadeAllowed() {
        noClasses().should().dependOnClassesThat()
                .resideInAnyPackage("java.util.logging..", "org.apache.commons.logging..")
                .check(allClasses);
    }

    /** 扫描结果自检：确保规则不是空跑。 */
    @Test
    void importedClassesCoverAllModules() throws IOException {
        int expectedModules = moduleClassDirectories().size();
        assertEquals(expectedModules, modulePackages.size(), "存在未采集到字节码的模块");
        if (expectedModules == 0) {
            fail("未发现任何模块的 target/classes，架构测试失效");
        }
    }

    private static Set<String> packagesOfLayer(String layerPrefix) {
        return modulePackages.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(layerPrefix))
                .flatMap(entry -> entry.getValue().stream())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static String[] toPackagePatterns(Collection<String> packages) {
        return packages.stream().map(name -> name + "..").toArray(String[]::new);
    }
}
