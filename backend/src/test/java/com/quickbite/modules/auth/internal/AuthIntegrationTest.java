/*
 * 测试数据：
 * - V4 种子骑手账户：user_id=3、email="courier@quickbite.test"、密码 "demo1234"、角色 COURIER。
 * - V4 种子商家账户 user_id=2 拥有门店 1、2、3 的授权，未拥有门店 999。
 * - 新注册骑手邮箱固定为 "new-rider@quickbite.test"、密码 "secret1234"、
 *   fullName="Riley Chen"、phone="13800002001"、vehicleType="MOTORCYCLE"。
 * - 使用 Spring Boot 完整上下文与真实 MySQL 8.4（Flyway V1-V4）；仅在 QUICKBITE_IT=true 时运行。
 *
 * 期望结果：
 * - 种子骑手可使用 "demo1234" 通过 AuthService 登录并返回 SessionUser(3, COURIER)。
 * - 新骑手注册写入 app_user（role=COURIER、邮箱/姓名/电话规范化、BCrypt 哈希）与
 *   courier（vehicle_type=MOTORCYCLE、is_available=1）各一行。
 * - 重复邮箱注册抛出 409/40900 冲突且不新增记录。
 * - 商家 user_id=2 通过门店 1 授权校验，访问门店 999 返回 403/40300。
 * - 测试事务结束时回滚，不污染种子数据库；共运行 4 个测试，期望 4 个通过。
 *
 * 测试过程：
 * 1. 启动 Spring Boot，由 Flyway 在全新 MySQL 8.4 库执行 V1-V4。
 * 2. 调用 AuthService 登录种子骑手并断言会话用户。
 * 3. 调用 registerCourier 并使用 JdbcClient 核对 app_user 与 courier 行及密码哈希。
 * 4. 断言重复邮箱与门店授权错误码，随后由测试事务回滚所有写入。
 */
package com.quickbite.modules.auth.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.session.SessionRole;
import com.quickbite.platform.session.SessionUser;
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
 * 验证认证服务在真实 MySQL 8.4 上的种子登录、骑手注册事务与门店授权查询。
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

    /** V4 种子骑手必须能使用演示密码登录并映射为 COURIER 角色。 */
    @Test
    void seedCourierCanAuthenticate() {
        SessionUser user = authService.authenticate("courier@quickbite.test", "demo1234");

        assertEquals(new SessionUser(3L, SessionRole.COURIER), user);
    }

    /** 骑手注册必须在同一事务写入 app_user 与 courier 并保存 BCrypt 哈希。 */
    @Test
    void registerCourierPersistsAccountAndProfile() {
        SessionUser registered = authService.registerCourier(
                "new-rider@quickbite.test", "secret1234", "Riley Chen", "13800002001", "MOTORCYCLE");

        assertTrue(registered.userId() > 0);
        assertEquals(SessionRole.COURIER, registered.role());

        Map<String, Object> account = jdbcClient
                .sql(
                        """
                        SELECT email, password_hash, full_name, phone, role
                          FROM app_user
                         WHERE user_id = :userId
                        """)
                .param("userId", registered.userId())
                .query()
                .singleRow();
        assertEquals("new-rider@quickbite.test", account.get("email"));
        assertEquals("Riley Chen", account.get("full_name"));
        assertEquals("13800002001", account.get("phone"));
        assertEquals("COURIER", account.get("role"));
        String passwordHash = (String) account.get("password_hash");
        assertNotEquals("secret1234", passwordHash);
        assertTrue(passwordEncoder.matches("secret1234", passwordHash));

        Map<String, Object> courier = jdbcClient
                .sql(
                        """
                        SELECT vehicle_type, is_available
                          FROM courier
                         WHERE user_id = :userId
                        """)
                .param("userId", registered.userId())
                .query()
                .singleRow();
        assertEquals("MOTORCYCLE", courier.get("vehicle_type"));
        assertEquals(Boolean.TRUE, courier.get("is_available"));
    }

    /** 使用已存在邮箱注册必须返回 409 冲突。 */
    @Test
    void rejectsDuplicateSeedEmail() {
        AuthException exception = assertThrows(
                AuthException.class,
                () -> authService.registerCourier(
                        "courier@quickbite.test", "secret1234", "Duplicate User", null, "EBIKE"));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
    }

    /** 种子商家必须通过授权门店校验并拒绝未授权门店。 */
    @Test
    void checksMerchantStoreAuthorization() {
        authService.requireMerchantStore(2L, 1L);

        AuthException exception = assertThrows(AuthException.class, () -> authService.requireMerchantStore(2L, 999L));
        assertEquals(HttpStatus.FORBIDDEN, exception.status());
        assertEquals(40300, exception.code());
    }
}
