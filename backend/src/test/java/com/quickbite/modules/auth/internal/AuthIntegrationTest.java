/*
 * 测试数据：
 * - V4 种子骑手账户：user_id=3、phone="13800001003"、密码 "demo1234"、角色 COURIER。
 * - V4 种子商家账户 user_id=2 拥有门店 1、2、3 的授权，未拥有门店 999。
 * - 新注册骑手邮箱固定为 "new-rider@quickbite.test"、密码 "secret1234"、
 *   fullName="Riley Chen"、phone="13800002001"、vehicleType="MOTORCYCLE"。
 * - 新注册顾客不填写邮箱、phone="13800002002"，无角色专属档案。
 * - 新注册商家不填写邮箱、phone="13800002003"，首店为 Test Kitchen /
 *   Shanghai / 100 Test Road / 31.2304,121.4737 / 021-55502000 / 09:00-21:00 / Chinese。
 * - 使用 Spring Boot 完整上下文与真实 MySQL 8.4（Flyway V1-V6）；仅在 QUICKBITE_IT=true 时运行。
 *
 * 期望结果：
 * - 种子骑手可使用手机号 "13800001003" 与 "demo1234" 登录并返回 SessionUser(3, COURIER)。
 * - 新骑手注册写入 app_user（role=COURIER、手机号/姓名/邮箱规范化、BCrypt 哈希）与
 *   courier（vehicle_type=MOTORCYCLE、is_available=1）各一行。
 * - 顾客与商家注册允许 email 为 NULL；顾客只写 app_user，商家同时写 app_user、store 与 merchant_store。
 * - 重复手机号注册或资料改号冲突抛出 409/40900，且不覆盖现有记录。
 * - 商家 user_id=2 通过门店 1 授权校验，访问门店 999 返回 403/40300。
 * - 资料更新持久化裁剪后的姓名与规范化手机号。
 * - 测试事务结束时回滚，不污染种子数据库；共运行 8 个测试，期望 8 个通过。
 *
 * 测试过程：
 * 1. 启动 Spring Boot，由 Flyway 在全新 MySQL 8.4 库执行 V1-V6。
 * 2. 调用 AuthService 登录种子骑手并断言会话用户。
 * 3. 调用 registerCourier 并使用 JdbcClient 核对 app_user 与 courier 行及密码哈希。
 * 4. 调用 registerCustomer 与 registerMerchant，核对账户、首店和 merchant_store 授权。
 * 5. 调用 updateProfile、断言重复手机号与门店授权错误码，随后由测试事务回滚所有写入。
 */
package com.quickbite.modules.auth.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.AuthUser;
import com.quickbite.platform.session.SessionRole;
import com.quickbite.platform.session.SessionUser;
import java.math.BigDecimal;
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
        SessionUser user = authService.authenticate(" 13800001003 ", "demo1234");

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

    /** 顾客注册必须只写 app_user，不生成骑手或门店授权档案。 */
    @Test
    void registerCustomerPersistsAccountOnly() {
        SessionUser registered = authService.registerCustomer(null, "secret1234", "Alex Customer", "13800002002");

        assertTrue(registered.userId() > 0);
        assertEquals(SessionRole.CUSTOMER, registered.role());
        Map<String, Object> account = jdbcClient
                .sql(
                        """
                        SELECT email, full_name, phone, role
                          FROM app_user
                         WHERE user_id = :userId
                        """)
                .param("userId", registered.userId())
                .query()
                .singleRow();
        assertEquals(null, account.get("email"));
        assertEquals("Alex Customer", account.get("full_name"));
        assertEquals("CUSTOMER", account.get("role"));
        assertEquals("13800002002", account.get("phone"));
        assertEquals(
                0,
                jdbcClient
                        .sql("SELECT COUNT(*) FROM courier WHERE user_id = :userId")
                        .param("userId", registered.userId())
                        .query(Integer.class)
                        .single());
        assertEquals(
                0,
                jdbcClient
                        .sql("SELECT COUNT(*) FROM merchant_store WHERE user_id = :userId")
                        .param("userId", registered.userId())
                        .query(Integer.class)
                        .single());
    }

    /** 商家注册必须在同一事务写入账户、首店和商家门店授权。 */
    @Test
    void registerMerchantPersistsInitialStoreAndAuthorization() {
        SessionUser registered = authService.registerMerchant(
                null,
                "secret1234",
                "Merchant Owner",
                "13800002003",
                "Test Kitchen",
                "Shanghai",
                "100 Test Road",
                new BigDecimal("31.2304"),
                new BigDecimal("121.4737"),
                "021-55502000",
                "09:00-21:00",
                "Chinese",
                "Neighborhood kitchen");

        assertTrue(registered.userId() > 0);
        assertEquals(SessionRole.MERCHANT, registered.role());
        Map<String, Object> account = jdbcClient
                .sql(
                        """
                        SELECT email, role
                          FROM app_user
                         WHERE user_id = :userId
                        """)
                .param("userId", registered.userId())
                .query()
                .singleRow();
        assertEquals(null, account.get("email"));
        assertEquals("MERCHANT", account.get("role"));

        Map<String, Object> store = jdbcClient
                .sql(
                        """
                        SELECT store_id, name, city, address, latitude, longitude, phone, opening_hours,
                               cuisine_type, description, is_open
                          FROM store
                         WHERE name = 'Test Kitchen'
                        """)
                .query()
                .singleRow();
        long storeId = ((Number) store.get("store_id")).longValue();
        assertEquals("Shanghai", store.get("city"));
        assertEquals("100 Test Road", store.get("address"));
        assertEquals(0, new BigDecimal("31.2304000").compareTo((BigDecimal) store.get("latitude")));
        assertEquals(0, new BigDecimal("121.4737000").compareTo((BigDecimal) store.get("longitude")));
        assertEquals("021-55502000", store.get("phone"));
        assertEquals("09:00-21:00", store.get("opening_hours"));
        assertEquals("Chinese", store.get("cuisine_type"));
        assertEquals("Neighborhood kitchen", store.get("description"));
        assertEquals(Boolean.TRUE, store.get("is_open"));
        assertEquals(
                1,
                jdbcClient
                        .sql(
                                """
                                SELECT COUNT(*)
                                  FROM merchant_store
                                 WHERE user_id = :userId
                                   AND store_id = :storeId
                                """)
                        .param("userId", registered.userId())
                        .param("storeId", storeId)
                        .query(Integer.class)
                        .single());
    }

    /** 资料更新必须持久化裁剪后的姓名与规范化手机号。 */
    @Test
    void updateProfilePersistsNormalizedFields() {
        AuthUser updated = authService.updateProfile(3L, " Drew Chen Updated ", " 13900000003 ");

        assertEquals("Drew Chen Updated", updated.fullName());
        assertEquals("13900000003", updated.phone());
        Map<String, Object> account = jdbcClient
                .sql(
                        """
                        SELECT full_name, phone
                          FROM app_user
                         WHERE user_id = 3
                        """)
                .query()
                .singleRow();
        assertEquals("Drew Chen Updated", account.get("full_name"));
        assertEquals("13900000003", account.get("phone"));
    }

    /** 使用已存在手机号注册必须返回 409 冲突。 */
    @Test
    void rejectsDuplicateSeedPhone() {
        AuthException exception = assertThrows(
                AuthException.class,
                () -> authService.registerCourier(
                        "duplicate@quickbite.test", "secret1234", "Duplicate User", "13800001003", "EBIKE"));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
    }

    /** 资料更新为他人手机号必须由数据库唯一约束拒绝并映射为 409。 */
    @Test
    void rejectsDuplicatePhoneOnProfileUpdate() {
        AuthException exception =
                assertThrows(AuthException.class, () -> authService.updateProfile(3L, null, "13800001002"));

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
