/*
 * 测试数据：
 * - V4 种子骑手账户：user_id=3、phone="13800001003"、密码 "demo1234"，在 user_role 中拥有 COURIER。
 * - V4 种子商家账户 user_id=2 拥有门店 1、2、3 的授权，未拥有门店 999。
 * - 新注册骑手邮箱 "new-rider@quickbite.test"、密码 "secret1234"、phone="13800002001"、MOTORCYCLE。
 * - 多角色验证：新建顾客 phone="13800002055"（密码 "secret1234"）后，以同手机号+同密码补绑 COURIER
 *   和 MERCHANT；已有手机号错误密码 "wrong-pass-123" 尝试补绑。
 * - 使用 Spring Boot 完整上下文与真实 MySQL 8.4（Flyway V1-V5、V7）；仅在 QUICKBITE_IT=true 时运行。
 *
 * 期望结果：
 * - V7 后 app_user 不含 role 列；user_role 主键 (user_id, role) 与级联外键生效，种子角色已回填。
 * - 新注册写入 app_user + user_role（骑手另写 courier，商家另写 store + merchant_store）。
 * - 已有手机号密码匹配可补绑新角色且 userId 不变、公共资料不被覆盖；同一角色重复提交幂等不重复建店。
 * - 登录必须同时匹配密码与所选 user_role；同一账号两个角色登录返回相同 userId 与各自角色。
 * - 资料改号唯一冲突返回 409/40900；商家门店授权隔离与资料更新保持不变；测试事务回滚。
 *
 * 测试过程：
 * 1. 启动 Spring Boot，由 Flyway 在全新 MySQL 8.4 库执行迁移至 V7。
 * 2. 调用 AuthService 注册、补绑角色与按角色登录并用 JdbcClient 核对 user_role 与角色子表行数。
 * 3. 调用 updateProfile、断言错误码与门店授权，随后由测试事务回滚所有写入。
 */
package com.quickbite.modules.auth.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.AuthUser;
import com.quickbite.platform.session.SessionRole;
import com.quickbite.platform.session.SessionUser;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 验证认证服务在真实 MySQL 8.4 与 user_role 表上的多角色归属、补绑与登录会话隔离。
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "QUICKBITE_IT", matches = "true")
class AuthIntegrationTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PasswordEncoder passwordEncoder;

    /** 迁移 V7 已删除 app_user.role 并回填 user_role；种子骑手可按 COURIER 登录但不可按 MERCHANT 登录。 */
    @Test
    void v7DropsLegacyRoleColumnAndBackfillsUserRole() {
        Integer legacyRoleColumns = jdbcClient
                .sql(
                        "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'app_user' AND column_name = 'role'")
                .query(Integer.class)
                .single();
        assertEquals(0, legacyRoleColumns);

        assertEquals(
                "COURIER",
                jdbcClient
                        .sql("SELECT role FROM user_role WHERE user_id = 3")
                        .query(String.class)
                        .single());
        SessionUser user = authService.authenticate(" 13800001003 ", "demo1234", SessionRole.COURIER);
        assertEquals(new SessionUser(3L, SessionRole.COURIER), user);

        AuthException notMerchant = assertThrows(
                AuthException.class, () -> authService.authenticate("13800001003", "demo1234", SessionRole.MERCHANT));
        assertEquals(HttpStatus.UNAUTHORIZED, notMerchant.status());
    }

    /** 新骑手注册写入不含 role 的 app_user、user_role 和 courier 表并保存 BCrypt 哈希。 */
    @Test
    void registerCourierPersistsAccountRoleAndProfile() {
        AuthService.RegistrationResult result = authService.registerCourier(
                "new-rider@quickbite.test", "secret1234", "Riley Chen", "13800002001", "MOTORCYCLE");

        assertTrue(result.created());
        SessionUser registered = result.sessionUser();
        assertEquals(SessionRole.COURIER, registered.role());
        Map<String, Object> account = jdbcClient
                .sql("SELECT email, password_hash, full_name, phone FROM app_user WHERE user_id = :userId")
                .param("userId", registered.userId())
                .query()
                .singleRow();
        assertEquals("new-rider@quickbite.test", account.get("email"));
        assertEquals("Riley Chen", account.get("full_name"));
        assertEquals("13800002001", account.get("phone"));
        String passwordHash = (String) account.get("password_hash");
        assertNotEquals("secret1234", passwordHash);
        assertTrue(passwordEncoder.matches("secret1234", passwordHash));
        assertEquals(List.of("COURIER"), rolesOf(registered.userId()));

        Map<String, Object> courier = jdbcClient
                .sql("SELECT vehicle_type, is_available FROM courier WHERE user_id = :userId")
                .param("userId", registered.userId())
                .query()
                .singleRow();
        assertEquals("MOTORCYCLE", courier.get("vehicle_type"));
        assertEquals(Boolean.TRUE, courier.get("is_available"));
    }

    /** 顾客新注册只写 app_user 与 user_role，不生成骑手或门店授权档案。 */
    @Test
    void registerCustomerPersistsAccountAndRoleOnly() {
        AuthService.RegistrationResult result =
                authService.registerCustomer(null, "secret1234", "Alex Customer", "13800002002");

        assertTrue(result.created());
        assertEquals(List.of("CUSTOMER"), rolesOf(result.sessionUser().userId()));
        assertEquals(
                0L,
                jdbcClient
                        .sql("SELECT COUNT(*) FROM courier WHERE user_id = :userId")
                        .param("userId", result.sessionUser().userId())
                        .query(Long.class)
                        .single());
        assertEquals(
                0L,
                jdbcClient
                        .sql("SELECT COUNT(*) FROM merchant_store WHERE user_id = :userId")
                        .param("userId", result.sessionUser().userId())
                        .query(Long.class)
                        .single());
    }

    /** 商家新注册写入账户、MERCHANT 角色、首店和商家门店授权。 */
    @Test
    void registerMerchantPersistsInitialStoreAndAuthorization() {
        AuthService.RegistrationResult result = authService.registerMerchant(
                null,
                "secret1234",
                "Merchant Owner",
                "13800002003",
                "Test Kitchen",
                "Shanghai",
                "100 Test Road",
                "021-55502000",
                "09:00-21:00",
                "Chinese",
                "Neighborhood kitchen");

        assertTrue(result.created());
        assertEquals(List.of("MERCHANT"), rolesOf(result.sessionUser().userId()));
        assertEquals(
                1L,
                jdbcClient
                        .sql("SELECT COUNT(*) FROM merchant_store WHERE user_id = :userId")
                        .param("userId", result.sessionUser().userId())
                        .query(Long.class)
                        .single());
    }

    /** 同一手机号+密码可补绑骑手角色：userId 不变、公共姓名保留、两个角色均可登录但互不影响。 */
    @Test
    void attachesSecondRoleToExistingPhoneAndLogsInPerRole() {
        long userId = authService
                .registerCustomer(null, "secret1234", "Dual Identity", "13800002055")
                .sessionUser()
                .userId();

        AuthService.RegistrationResult attached = authService.registerCourier(
                "ignored-change@quickbite.test", "secret1234", "Changed Name", "13800002055", "MOTORCYCLE");

        assertTrue(attached.created());
        assertEquals(userId, attached.sessionUser().userId());
        assertEquals(SessionRole.COURIER, attached.sessionUser().role());
        assertEquals(List.of("CUSTOMER", "COURIER"), rolesOf(userId));
        assertEquals(
                "Dual Identity",
                jdbcClient
                        .sql("SELECT full_name FROM app_user WHERE user_id = :userId")
                        .param("userId", userId)
                        .query(String.class)
                        .single());
        assertEquals(
                "MOTORCYCLE",
                jdbcClient
                        .sql("SELECT vehicle_type FROM courier WHERE user_id = :userId")
                        .param("userId", userId)
                        .query(String.class)
                        .single());

        assertEquals(
                new SessionUser(userId, SessionRole.CUSTOMER),
                authService.authenticate("13800002055", "secret1234", SessionRole.CUSTOMER));
        assertEquals(
                new SessionUser(userId, SessionRole.COURIER),
                authService.authenticate("13800002055", "secret1234", SessionRole.COURIER));
        assertEquals(
                SessionRole.COURIER, authService.getUser(attached.sessionUser()).role());
        assertEquals(
                SessionRole.CUSTOMER,
                authService
                        .getUser(new SessionUser(userId, SessionRole.CUSTOMER))
                        .role());

        AuthException notMerchant = assertThrows(
                AuthException.class, () -> authService.authenticate("13800002055", "secret1234", SessionRole.MERCHANT));
        assertEquals(HttpStatus.UNAUTHORIZED, notMerchant.status());
    }

    /** 向已有账号补绑商家角色创建授权门店；重复同角色注册幂等且不再新增门店。 */
    @Test
    void attachesMerchantRoleThenIsIdempotentOnRepeat() {
        long userId = authService
                .registerCustomer(null, "secret1234", "Future Owner", "13800002066")
                .sessionUser()
                .userId();

        AuthService.RegistrationResult first = authService.registerMerchant(
                null,
                "secret1234",
                "Future Owner",
                "13800002066",
                "Dual Kitchen",
                "Shanghai",
                "66 Dual Road",
                "021-66001",
                "10-22",
                null,
                null);
        AuthService.RegistrationResult repeat = authService.registerMerchant(
                null,
                "secret1234",
                "Future Owner",
                "13800002066",
                "Duplicate Kitchen",
                "Shanghai",
                "67 Dual Road",
                "021-66002",
                "10-22",
                null,
                null);

        assertTrue(first.created());
        assertFalse(repeat.created());
        assertEquals(List.of("CUSTOMER", "MERCHANT"), rolesOf(userId));
        assertEquals(
                1L,
                jdbcClient
                        .sql("SELECT COUNT(*) FROM merchant_store WHERE user_id = :userId")
                        .param("userId", userId)
                        .query(Long.class)
                        .single());
        assertEquals(
                0L,
                jdbcClient
                        .sql("SELECT COUNT(*) FROM store WHERE name = 'Duplicate Kitchen'")
                        .query(Long.class)
                        .single());
        assertEquals(
                new SessionUser(userId, SessionRole.MERCHANT),
                authService.authenticate("13800002066", "secret1234", SessionRole.MERCHANT));
    }

    /** 已有手机号密码错误补绑角色返回 401 且不写入 user_role。 */
    @Test
    void rejectsRoleAttachWithWrongPassword() {
        AuthException exception = assertThrows(
                AuthException.class,
                () -> authService.registerCustomer(null, "wrong-pass-123", "Attacker", "13800001003"));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status());
        assertEquals(40100, exception.code());
        assertEquals(List.of("COURIER"), rolesOf(3L));
    }

    /** 资料更新保留当前会话角色，且重复手机号更新返回 409。 */
    @Test
    void updateProfileUsesSessionRoleAndEnforcesUniquePhone() {
        SessionUser courierSession = new SessionUser(3L, SessionRole.COURIER);
        AuthUser updated = authService.updateProfile(courierSession, " Drew Chen Updated ", " 13900000003 ");
        assertEquals("Drew Chen Updated", updated.fullName());
        assertEquals("13900000003", updated.phone());
        assertEquals(SessionRole.COURIER, updated.role());

        AuthException duplicate =
                assertThrows(AuthException.class, () -> authService.updateProfile(courierSession, null, "13800001002"));
        assertEquals(HttpStatus.CONFLICT, duplicate.status());
        assertEquals(40900, duplicate.code());
    }

    /** 删除账户时外键 ON DELETE CASCADE 必须同步清理该账号的 user_role 行。 */
    @Test
    void userRoleForeignKeyCascadesOnAccountDelete() {
        long userId = authService
                .registerCustomer(null, "secret1234", "Cascade Owner", "13800002088")
                .sessionUser()
                .userId();
        assertEquals(List.of("CUSTOMER"), rolesOf(userId));

        int deleted = jdbcClient
                .sql("DELETE FROM app_user WHERE user_id = :userId")
                .param("userId", userId)
                .update();

        assertEquals(1, deleted);
        assertEquals(List.of(), rolesOf(userId));
    }

    /** 种子商家必须通过授权门店校验并拒绝未授权门店。 */
    @Test
    void checksMerchantStoreAuthorization() {
        authService.requireMerchantStore(2L, 1L);

        AuthException exception = assertThrows(AuthException.class, () -> authService.requireMerchantStore(2L, 999L));
        assertEquals(HttpStatus.FORBIDDEN, exception.status());
        assertEquals(40300, exception.code());
    }

    private List<String> rolesOf(long userId) {
        return jdbcClient
                .sql(
                        "SELECT role FROM user_role WHERE user_id = :userId ORDER BY FIELD(role, 'CUSTOMER', 'MERCHANT', 'COURIER')")
                .param("userId", userId)
                .query(String.class)
                .list();
    }
}
