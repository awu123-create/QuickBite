/*
 * 测试数据：
 * - 生产类导入根包 com.quickbite（排除测试类），模块切片包模式 com.quickbite.modules.(*)..。
 * - 表归属注册表共 14 张表：V1 基线 13 张（app_user(auth)、customer_address(address)、
 *   store(store)、merchant_store(store)、menu_category(menu)、menu_item(menu)、cart_item(cart)、
 *   orders(order)、order_item(order)、courier(courier)、delivery(delivery)、review(review)、
 *   review_image(review)）加 V7 新增 user_role(auth)；与全部迁移建表集合对账且 V1 仍保持 13 张。
 * - 夹具类：AlphaConsumer（访问本模块 internal 与 beta 公开 API）、AlphaViolator（跨模块访问
 *   beta.internal）、CommonViolator（非模块包访问 beta.internal）。
 * - 临时目录正反样例：跨模块 UPDATE/DELETE、非模块包 INSERT、归属模块内合法 UPDATE 与带
 *   EXISTS (SELECT 1 FROM orders ...) 的子查询、只读 SELECT、注释内写表语句。
 *
 * 期望结果：
 * - platform 不依赖 modules；各业务模块切片无循环依赖；模块外生产类不依赖模块 internal 包；
 *   生产类无字段注入；全部迁移建表集合与 14 表注册表完全一致；现有源码无越权写表 SQL。
 * - 合法夹具通过 internal 访问规则，跨模块与非模块违规夹具分别被规则拦截。
 * - 写表扫描正例 0 误报，反例准确捕获全部违规写表且不命中 SELECT 与注释。
 *
 * 测试过程：
 * 1. 通过 ArchUnit ClassFileImporter 导入生产类并逐条执行 ArchRule.check。
 * 2. 用 importClasses 显式导入正反夹具，断言允许通过、违规抛出 AssertionError。
 * 3. 在 @TempDir 下写入正反 Java 源文件，调用写表扫描器并断言违规表名集合与数量。
 * 本测试只依赖文件系统与编译产物，不启动 Spring 上下文，也不连接数据库。
 */
package com.quickbite.architecture;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;
import static com.tngtech.archunit.library.modules.syntax.ModuleRuleDefinition.modules;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.quickbite.architecture.fixture.common.CommonViolator;
import com.quickbite.architecture.fixture.modules.alpha.AlphaConsumer;
import com.quickbite.architecture.fixture.modules.alpha.AlphaViolator;
import com.quickbite.architecture.fixture.modules.alpha.internal.AlphaSecret;
import com.quickbite.architecture.fixture.modules.beta.BetaPublicApi;
import com.quickbite.architecture.fixture.modules.beta.internal.BetaSecret;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 验证 QuickBite 模块边界（platform 纯净性、模块无环、internal 封装、构造器注入与 SQL 写表独占）。
 */
class ModuleArchitectureTest {

    private static final String ROOT_PACKAGE = "com.quickbite";

    private static final Path PRODUCTION_SOURCE_ROOT = Path.of("src", "main", "java", "com", "quickbite");

    private static final Path MIGRATION_DIRECTORY = Path.of("src", "main", "resources", "db", "migration");

    private static final Path BASELINE_CREATE_TABLE_MIGRATION = MIGRATION_DIRECTORY.resolve("V1__create_tables.sql");

    /** 关系表到唯一业务归属模块的映射（含 V7 新增的 user_role）。 */
    private static final Map<String, String> EXCLUSIVE_TABLE_OWNERS = Map.ofEntries(
            Map.entry("app_user", "auth"),
            Map.entry("user_role", "auth"),
            Map.entry("customer_address", "address"),
            Map.entry("store", "store"),
            Map.entry("merchant_store", "store"),
            Map.entry("menu_category", "menu"),
            Map.entry("menu_item", "menu"),
            Map.entry("cart_item", "cart"),
            Map.entry("orders", "order"),
            Map.entry("order_item", "order"),
            Map.entry("courier", "courier"),
            Map.entry("delivery", "delivery"),
            Map.entry("review", "review"),
            Map.entry("review_image", "review"));

    private static final Pattern CREATE_TABLE_PATTERN =
            Pattern.compile("(?i)\\bCREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?`?([a-zA-Z_][a-zA-Z0-9_]*)`?");

    private static final Pattern WRITE_SQL_PATTERN =
            Pattern.compile("(?i)\\b(?:INSERT\\s+INTO|UPDATE|DELETE\\s+FROM)\\s+`?([a-zA-Z_][a-zA-Z0-9_]*)`?");

    private static final Pattern STRING_LITERAL_PATTERN =
            Pattern.compile("\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\\\r\\n])*\"");

    private static final JavaClasses PRODUCTION_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(ROOT_PACKAGE);

    /** 平台层不得反向依赖业务模块。 */
    @Test
    void platform_doesNotDependOnModules() {
        noClasses()
                .that()
                .resideInAPackage(ROOT_PACKAGE + ".platform..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage(ROOT_PACKAGE + ".modules..")
                .check(PRODUCTION_CLASSES);
    }

    /** 各业务模块切片之间不得存在循环依赖。 */
    @Test
    void modules_areFreeOfCycles() {
        modules()
                .definedByPackages(ROOT_PACKAGE + ".modules.(*)..")
                .should()
                .beFreeOfCycles()
                .check(PRODUCTION_CLASSES);
    }

    /** 模块之外的任何生产类不得依赖该模块 internal 包下的类。 */
    @Test
    void moduleInternalPackages_areNotAccessedFromOutsideModule() {
        noExternalAccessToModuleInternal(ROOT_PACKAGE).check(PRODUCTION_CLASSES);
    }

    /** 生产类一律使用构造器注入，禁止字段注入。 */
    @Test
    void productionClasses_doNotUseFieldInjection() {
        NO_CLASSES_SHOULD_USE_FIELD_INJECTION.check(PRODUCTION_CLASSES);
    }

    /** 验证 internal 访问规则放行本模块内部访问与其他模块公开 API。 */
    @Test
    void internalAccessRule_allowsSameModuleInternalAndPublicApi() {
        JavaClasses allowed = new ClassFileImporter()
                .importClasses(AlphaConsumer.class, AlphaSecret.class, BetaPublicApi.class, BetaSecret.class);
        noExternalAccessToModuleInternal("com.quickbite.architecture.fixture").check(allowed);
    }

    /** 验证 internal 访问规则拦截跨模块访问其他模块 internal。 */
    @Test
    void internalAccessRule_blocksCrossModuleInternalAccess() {
        JavaClasses violating = new ClassFileImporter().importClasses(AlphaViolator.class, BetaSecret.class);
        AssertionError error = assertThrows(
                AssertionError.class, () -> noExternalAccessToModuleInternal("com.quickbite.architecture.fixture")
                        .check(violating));
        assertTrue(error.getMessage().contains("AlphaViolator"), error.getMessage());
        assertTrue(error.getMessage().contains("BetaSecret"), error.getMessage());
    }

    /** 验证 internal 访问规则拦截非模块包访问模块 internal。 */
    @Test
    void internalAccessRule_blocksNonModuleInternalAccess() {
        JavaClasses violating = new ClassFileImporter().importClasses(CommonViolator.class, BetaSecret.class);
        AssertionError error = assertThrows(
                AssertionError.class, () -> noExternalAccessToModuleInternal("com.quickbite.architecture.fixture")
                        .check(violating));
        assertTrue(error.getMessage().contains("CommonViolator"), error.getMessage());
        assertTrue(error.getMessage().contains("BetaSecret"), error.getMessage());
    }

    /** 对照 V1 基线与全部迁移脚本校验表注册表不多不少，且 V1 保持 13 张不变。 */
    @Test
    void migrationTables_matchExclusiveTableRegistry() throws IOException {
        assertTrue(Files.isRegularFile(BASELINE_CREATE_TABLE_MIGRATION), "找不到基线迁移脚本");
        Set<String> baselineTables =
                extractCreatedTables(Files.readString(BASELINE_CREATE_TABLE_MIGRATION, StandardCharsets.UTF_8));
        assertEquals(13, baselineTables.size(), "V1 基线建表数量必须为 13");

        Set<String> allCreatedTables = new TreeSet<>();
        try (Stream<Path> migrations = Files.list(MIGRATION_DIRECTORY)) {
            for (Path migration : migrations
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().matches("V\\d+__.*\\.sql"))
                    .sorted()
                    .toList()) {
                allCreatedTables.addAll(extractCreatedTables(Files.readString(migration, StandardCharsets.UTF_8)));
            }
        }
        assertEquals(new TreeSet<>(EXCLUSIVE_TABLE_OWNERS.keySet()), allCreatedTables);
    }

    /** 扫描生产源码，确保写表 SQL 只出现在归属模块 modules/<owner> 下。 */
    @Test
    void productionSources_keepExclusiveWriteTableOwnership() throws IOException {
        assertTrue(Files.isDirectory(PRODUCTION_SOURCE_ROOT), "应从 backend/ 目录运行测试: " + PRODUCTION_SOURCE_ROOT);
        Map<String, List<String>> offenders = findWriteTableOffenders(PRODUCTION_SOURCE_ROOT);
        assertTrue(offenders.isEmpty(), "越权写表 SQL（只允许归属模块写表）: " + offenders);
    }

    /** 写表扫描器正例：归属模块写表、跨表只读 SELECT/EXISTS 与注释中的写表语句均不误报。 */
    @Test
    void writeTableScan_allowsOwnerWritesReadOnlySelectsAndComments(@TempDir Path tempDir) throws IOException {
        Path repo = tempDir.resolve(Path.of("modules", "delivery", "internal", "DeliveryRepository.java"));
        Files.createDirectories(repo.getParent());
        Files.writeString(
                repo,
                """
                package com.quickbite.modules.delivery.internal;
                // INSERT INTO orders (order_id) VALUES (1)
                /** DELETE FROM courier WHERE user_id = 1 */
                class DeliveryRepository {
                    String claimSql = "UPDATE delivery SET courier_id = :cid WHERE order_id = :oid";
                    String poolSql = \"\"\"
                        UPDATE delivery
                           SET courier_id = :cid
                         WHERE order_id = :oid
                           AND EXISTS (
                               SELECT 1 FROM orders
                                WHERE orders.order_id = delivery.order_id
                           )
                        \"\"\";
                    String readOnly = "SELECT * FROM courier WHERE is_available = 1";
                }
                """,
                StandardCharsets.UTF_8);
        assertTrue(findWriteTableOffenders(tempDir).isEmpty());
    }

    /** 写表扫描器反例：跨模块写表与非模块包写表必须全部捕获，同文件内 SELECT 与注释不计入。 */
    @Test
    void writeTableScan_flagsForeignModuleAndNonModuleWrites(@TempDir Path tempDir) throws IOException {
        Path crossModule = tempDir.resolve(Path.of("modules", "order", "internal", "BadOrderSql.java"));
        Files.createDirectories(crossModule.getParent());
        Files.writeString(
                crossModule,
                """
                package com.quickbite.modules.order.internal;
                class BadOrderSql {
                    String badUpdate = "UPDATE courier SET is_available = 1 WHERE user_id = 1";
                    String badDelete = \"\"\"
                        DELETE FROM review WHERE order_id = :oid
                        \"\"\";
                    String okSelect = "SELECT * FROM review";
                    // DELETE FROM orders WHERE order_id = 1
                }
                """,
                StandardCharsets.UTF_8);
        Path platformWrite = tempDir.resolve(Path.of("platform", "api", "BadPlatformSql.java"));
        Files.createDirectories(platformWrite.getParent());
        Files.writeString(
                platformWrite,
                """
                package com.quickbite.platform.api;
                class BadPlatformSql {
                    String badInsert = "insert into orders (order_id) values (1)";
                }
                """,
                StandardCharsets.UTF_8);

        Map<String, List<String>> offenders = findWriteTableOffenders(tempDir);
        assertEquals(Set.of("courier", "review", "orders"), offenders.keySet(), offenders.toString());
        assertEquals(1, offenders.get("courier").size(), offenders.toString());
        assertEquals(1, offenders.get("review").size(), offenders.toString());
        assertEquals(1, offenders.get("orders").size(), offenders.toString());
    }

    private static Set<String> extractCreatedTables(String sql) {
        Matcher matcher = CREATE_TABLE_PATTERN.matcher(sql);
        Set<String> createdTables = new TreeSet<>();
        while (matcher.find()) {
            createdTables.add(matcher.group(1).toLowerCase(Locale.ROOT));
        }
        return createdTables;
    }

    private static ArchRule noExternalAccessToModuleInternal(String rootPackage) {
        String modulePackages = rootPackage + ".modules..";
        ArchRule crossModuleRule = modules()
                .definedByPackages(rootPackage + ".modules.(*)..")
                .should()
                .onlyDependOnEachOtherThroughClassesThat()
                .resideOutsideOfPackage("..internal..")
                .allowEmptyShould(true);
        ArchRule nonModuleRule = noClasses()
                .that()
                .resideOutsideOfPackage(modulePackages)
                .should()
                .dependOnClassesThat(resideInAPackage(modulePackages).and(resideInAPackage("..internal..")))
                .allowEmptyShould(true);
        return CompositeArchRule.of(crossModuleRule).and(nonModuleRule);
    }

    private static Map<String, List<String>> findWriteTableOffenders(Path scanRoot) throws IOException {
        Map<String, List<String>> offenders = new HashMap<>();
        try (Stream<Path> paths = Files.walk(scanRoot)) {
            for (Path file : paths.filter(Files::isRegularFile)
                    .filter(file -> file.getFileName().toString().endsWith(".java"))
                    .toList()) {
                String owner = moduleOwnerOf(scanRoot, file);
                String source = stripJavaComments(Files.readString(file, StandardCharsets.UTF_8));
                Matcher literalMatcher = STRING_LITERAL_PATTERN.matcher(source);
                String relative = scanRoot.relativize(file).toString();
                while (literalMatcher.find()) {
                    String literal = literalMatcher.group();
                    Matcher writeMatcher = WRITE_SQL_PATTERN.matcher(literal);
                    while (writeMatcher.find()) {
                        String table = writeMatcher.group(1).toLowerCase(Locale.ROOT);
                        String tableOwner = EXCLUSIVE_TABLE_OWNERS.get(table);
                        if (tableOwner != null && !tableOwner.equals(owner)) {
                            List<String> files = offenders.computeIfAbsent(table, ignored -> new ArrayList<>());
                            if (!files.contains(relative)) {
                                files.add(relative);
                            }
                        }
                    }
                }
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return offenders;
    }

    private static String moduleOwnerOf(Path scanRoot, Path file) {
        Path relative = scanRoot.relativize(file);
        if (relative.getNameCount() >= 3 && "modules".equals(relative.getName(0).toString())) {
            return relative.getName(1).toString();
        }
        return null;
    }

    private static String stripJavaComments(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int len = source.length();
        int i = 0;
        while (i < len) {
            if (source.startsWith("\"\"\"", i)) {
                int end = source.indexOf("\"\"\"", i + 3);
                if (end < 0) {
                    out.append(source, i, len);
                    break;
                }
                out.append(source, i, end + 3);
                i = end + 3;
            } else if (source.charAt(i) == '"') {
                out.append('"');
                i++;
                while (i < len) {
                    char ch = source.charAt(i);
                    out.append(ch);
                    i++;
                    if (ch == '\\' && i < len) {
                        out.append(source.charAt(i));
                        i++;
                    } else if (ch == '"') {
                        break;
                    }
                }
            } else if (source.startsWith("//", i)) {
                int nl = source.indexOf('\n', i + 2);
                if (nl < 0) {
                    break;
                }
                out.append('\n');
                i = nl + 1;
            } else if (source.startsWith("/*", i)) {
                int end = source.indexOf("*/", i + 2);
                if (end < 0) {
                    break;
                }
                out.append(' ');
                i = end + 2;
            } else {
                out.append(source.charAt(i));
                i++;
            }
        }
        return out.toString();
    }
}
