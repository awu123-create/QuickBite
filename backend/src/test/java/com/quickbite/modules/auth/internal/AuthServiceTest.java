/*
 * 测试数据：
 * - 新骑手注册输入：email=" New@QuickBite.Test "、password="secret1234"、fullName=" Drew Chen "、
 *   phone=" 13800001003 "、vehicleType="ebike"；新账户仓储 insert 返回 userId=42。
 * - 已存在账号：StoredUser(userId=7, email="existing@quickbite.test", passwordHash="hashed-password",
 *   fullName="Existing User", phone="13800001003")。
 * - 顾客注册输入：email="   "、fullName=" Alex Customer "、phone=" 13800002002 "，insert 返回 userId=43。
 * - 商家注册首店字段：Test Kitchen / Shanghai / 100 Test Road / 021-55502000 / 09:00-21:00 / Chinese。
 * - 登录场景：StoredUser(userId=3, phone="13800001003", passwordHash="hashed-password")。
 * - 会话场景：MockHttpSession 分别保存 CUSTOMER(1)、COURIER(3)、MERCHANT(2) 或为空。
 *
 * 期望结果：
 * - 新手机号注册写入 app_user 与首个 user_role，新建角色关系返回 created=true 并执行档案/首店初始化。
 * - 已有手机号密码匹配时向同一 userId 补绑新角色，不改写密码或公共资料；密码错误返回 401 且不写库。
 * - 已拥有目标角色时幂等返回 created=false，不重复创建骑手档案或门店。
 * - 登录要求手机号、密码与 (user_id, role) 角色归属同时匹配，否则统一返回 401/40100。
 * - 资料返回的 role 始终来自当前会话角色；会话角色与门店授权检查保持原语义。
 * - 共运行 19 个测试，期望 19 个通过。
 *
 * 测试过程：
 * 1. 使用 Mockito 构造 AppUserRepository、PasswordEncoder、骑手与商家注册端口替身。
 * 2. 直接调用 AuthService 注册、资料更新、登录、会话与门店授权方法并断言结果或异常状态码。
 * 3. 用真实 BCryptPasswordEncoder 校验 V4 种子哈希兼容性。
 * 本测试不启动 Spring 上下文，也不连接数据库。
 */
package com.quickbite.modules.auth.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.AuthUser;
import com.quickbite.modules.auth.CourierRegistrationPort;
import com.quickbite.modules.auth.MerchantRegistrationPort;
import com.quickbite.platform.session.SessionKeys;
import com.quickbite.platform.session.SessionRole;
import com.quickbite.platform.session.SessionUser;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 验证认证服务注册与角色补绑事务、按入口角色登录、资料快照与会话鉴权。
 */
class AuthServiceTest {

    private AppUserRepository appUserRepository;
    private PasswordEncoder passwordEncoder;
    private CourierRegistrationPort courierRegistrationPort;
    private MerchantRegistrationPort merchantRegistrationPort;
    private AuthService authService;

    /** 初始化认证服务与其 Mockito 替身依赖。 */
    @BeforeEach
    void setUp() {
        appUserRepository = mock(AppUserRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        courierRegistrationPort = mock(CourierRegistrationPort.class);
        merchantRegistrationPort = mock(MerchantRegistrationPort.class);
        authService =
                new AuthService(appUserRepository, passwordEncoder, courierRegistrationPort, merchantRegistrationPort);
    }

    /** 新手机号注册骑手必须写入账户与首个角色并创建骑手档案。 */
    @Test
    void registersCourierAndCreatesInitialProfile() {
        when(appUserRepository.findByPhone("13800001003")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("secret1234")).thenReturn("hashed-password");
        when(appUserRepository.insert("new@quickbite.test", "hashed-password", "Drew Chen", "13800001003"))
                .thenReturn(42L);
        when(appUserRepository.insertRoleIfAbsent(42L, SessionRole.COURIER)).thenReturn(true);
        when(courierRegistrationPort.hasCourier(42L)).thenReturn(false);

        AuthService.RegistrationResult result = authService.registerCourier(
                " New@QuickBite.Test ", "secret1234", " Drew Chen ", " 13800001003 ", "ebike");

        assertTrue(result.created());
        assertEquals(new SessionUser(42L, SessionRole.COURIER), result.sessionUser());
        verify(appUserRepository).insert("new@quickbite.test", "hashed-password", "Drew Chen", "13800001003");
        verify(appUserRepository).insertRoleIfAbsent(42L, SessionRole.COURIER);
        verify(courierRegistrationPort).createCourier(42L, "EBIKE", true);
    }

    /** 已有手机号密码正确且尚未拥有该角色时，补绑同一账户并初始化骑手档案。 */
    @Test
    void attachesCourierRoleToExistingPhoneWithoutRewritingAccount() {
        StoredUser existing = storedUser(7L, "existing@quickbite.test", "13800001003");
        when(appUserRepository.findByPhone("13800001003")).thenReturn(Optional.of(existing));
        when(passwordEncoder.matches("secret1234", "hashed-password")).thenReturn(true);
        when(appUserRepository.insertRoleIfAbsent(7L, SessionRole.COURIER)).thenReturn(true);
        when(courierRegistrationPort.hasCourier(7L)).thenReturn(false);

        AuthService.RegistrationResult result = authService.registerCourier(
                "other@quickbite.test", "secret1234", "Ignored Name", "13800001003", "ebike");

        assertTrue(result.created());
        assertEquals(new SessionUser(7L, SessionRole.COURIER), result.sessionUser());
        verify(appUserRepository, never()).insert(anyString(), anyString(), anyString(), anyString());
        verify(passwordEncoder, never()).encode(anyString());
        verify(courierRegistrationPort).createCourier(7L, "EBIKE", true);
    }

    /** 补绑角色时若已有骑手档案则复用，不重复插入 courier 行。 */
    @Test
    void reusesExistingCourierProfileWhenGrantingRoleRow() {
        StoredUser existing = storedUser(7L, "existing@quickbite.test", "13800001003");
        when(appUserRepository.findByPhone("13800001003")).thenReturn(Optional.of(existing));
        when(passwordEncoder.matches("secret1234", "hashed-password")).thenReturn(true);
        when(appUserRepository.insertRoleIfAbsent(7L, SessionRole.COURIER)).thenReturn(true);
        when(courierRegistrationPort.hasCourier(7L)).thenReturn(true);

        AuthService.RegistrationResult result =
                authService.registerCourier(null, "secret1234", "Existing User", "13800001003", "EBIKE");

        assertTrue(result.created());
        verify(courierRegistrationPort, never()).createCourier(anyLong(), anyString(), anyBoolean());
    }

    /** 已拥有目标角色时幂等返回 created=false，且不执行档案或首店副作用。 */
    @Test
    void idempotentAttachDoesNotDuplicateProfileOrStore() {
        StoredUser existing = storedUser(7L, "existing@quickbite.test", "13800001003");
        when(appUserRepository.findByPhone("13800001003")).thenReturn(Optional.of(existing));
        when(passwordEncoder.matches("secret1234", "hashed-password")).thenReturn(true);
        when(appUserRepository.insertRoleIfAbsent(7L, SessionRole.MERCHANT)).thenReturn(false);

        AuthService.RegistrationResult result = authService.registerMerchant(
                null,
                "secret1234",
                "Existing User",
                "13800001003",
                "Another Kitchen",
                "Shanghai",
                "9 Road",
                "021-1",
                "09-21",
                null,
                null);

        assertFalse(result.created());
        assertEquals(new SessionUser(7L, SessionRole.MERCHANT), result.sessionUser());
        verifyNoInteractions(merchantRegistrationPort, courierRegistrationPort);
    }

    /** 已有手机号密码不匹配返回 401，且绝不写入角色关系或档案。 */
    @Test
    void rejectsExistingPhoneAttachWithWrongPassword() {
        when(appUserRepository.findByPhone("13800001003")).thenReturn(Optional.of(storedUser(7L)));
        when(passwordEncoder.matches("wrong-pass", "hashed-password")).thenReturn(false);

        AuthException exception = assertThrows(
                AuthException.class,
                () -> authService.registerCourier(null, "wrong-pass", "Drew Chen", "13800001003", "BICYCLE"));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status());
        assertEquals(40100, exception.code());
        verify(appUserRepository, never()).insertRoleIfAbsent(anyLong(), any());
        verify(appUserRepository, never()).insert(anyString(), anyString(), anyString(), anyString());
        verifyNoInteractions(courierRegistrationPort, merchantRegistrationPort);
    }

    /** 并发新建同一手机号触发数据库唯一约束冲突时返回 409。 */
    @Test
    void mapsConcurrentPhoneInsertConflictTo409() {
        when(appUserRepository.findByPhone("13800002002")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("secret1234")).thenReturn("hashed-password");
        when(appUserRepository.insert(null, "hashed-password", "Alex Customer", "13800002002"))
                .thenThrow(new DuplicateKeyException("duplicate phone"));

        AuthException exception = assertThrows(
                AuthException.class,
                () -> authService.registerCustomer(null, "secret1234", "Alex Customer", "13800002002"));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
        verify(appUserRepository, never()).insertRoleIfAbsent(anyLong(), any());
    }

    /** 非法车型必须返回 400 参数错误且不访问数据库。 */
    @Test
    void rejectsInvalidVehicleType() {
        AuthException exception = assertThrows(
                AuthException.class,
                () -> authService.registerCourier(
                        "new@quickbite.test", "secret1234", "Drew Chen", "13800001003", "SKATEBOARD"));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(appUserRepository);
        verifyNoInteractions(courierRegistrationPort, merchantRegistrationPort);
    }

    /** 顾客新注册写入 CUSTOMER 角色且不初始化骑手或商家资料。 */
    @Test
    void registersCustomerWithoutRoleProfile() {
        when(appUserRepository.findByPhone("13800002002")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("secret1234")).thenReturn("hashed-password");
        when(appUserRepository.insert(null, "hashed-password", "Alex Customer", "13800002002"))
                .thenReturn(43L);
        when(appUserRepository.insertRoleIfAbsent(43L, SessionRole.CUSTOMER)).thenReturn(true);

        AuthService.RegistrationResult result =
                authService.registerCustomer("   ", "secret1234", " Alex Customer ", " 13800002002 ");

        assertTrue(result.created());
        assertEquals(new SessionUser(43L, SessionRole.CUSTOMER), result.sessionUser());
        verify(appUserRepository).insert(null, "hashed-password", "Alex Customer", "13800002002");
        verifyNoInteractions(courierRegistrationPort, merchantRegistrationPort);
    }

    /** 商家新注册写入 MERCHANT 角色并创建首店与授权。 */
    @Test
    void registersMerchantAndCreatesInitialStore() {
        when(appUserRepository.findByPhone("13800002000")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("secret1234")).thenReturn("hashed-password");
        when(appUserRepository.insert(
                        "merchant-new@quickbite.test", "hashed-password", "Merchant Owner", "13800002000"))
                .thenReturn(44L);
        when(appUserRepository.insertRoleIfAbsent(44L, SessionRole.MERCHANT)).thenReturn(true);
        when(merchantRegistrationPort.createMerchantStore(
                        44L,
                        "Test Kitchen",
                        "Shanghai",
                        "100 Test Road",
                        "021-55502000",
                        "09:00-21:00",
                        "Chinese",
                        null))
                .thenReturn(5L);

        AuthService.RegistrationResult result = authService.registerMerchant(
                " Merchant-New@QuickBite.Test ",
                "secret1234",
                " Merchant Owner ",
                " 13800002000 ",
                " Test Kitchen ",
                " Shanghai ",
                " 100 Test Road ",
                " 021-55502000 ",
                " 09:00-21:00 ",
                " Chinese ",
                "   ");

        assertTrue(result.created());
        assertEquals(new SessionUser(44L, SessionRole.MERCHANT), result.sessionUser());
        verify(merchantRegistrationPort)
                .createMerchantStore(
                        44L,
                        "Test Kitchen",
                        "Shanghai",
                        "100 Test Road",
                        "021-55502000",
                        "09:00-21:00",
                        "Chinese",
                        null);
        verifyNoInteractions(courierRegistrationPort);
    }

    /** 商家注册缺少首店字段必须在访问数据库前返回 400。 */
    @Test
    void rejectsMerchantWithoutRequiredStoreFields() {
        AuthException exception = assertThrows(
                AuthException.class,
                () -> authService.registerMerchant(
                        "merchant-new@quickbite.test",
                        "secret1234",
                        "Merchant Owner",
                        "13800002000",
                        " ",
                        "Shanghai",
                        "100 Test Road",
                        "021-55502000",
                        "09:00-21:00",
                        null,
                        null));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(appUserRepository, passwordEncoder, courierRegistrationPort, merchantRegistrationPort);
    }

    /** 资料更新必须裁剪姓名并更新手机号，返回角色取当前会话角色。 */
    @Test
    void updatesProfileAndNormalizesPhone() {
        SessionUser sessionUser = new SessionUser(3L, SessionRole.COURIER);
        when(appUserRepository.findById(3L))
                .thenReturn(Optional.of(storedUser(3L, "courier@quickbite.test", "13800001003")));
        when(appUserRepository.updateProfile(3L, "Drew Chen", "13900000003"))
                .thenReturn(Optional.of(
                        new StoredUser(3L, "courier@quickbite.test", "hashed-password", "Drew Chen", "13900000003")));

        AuthUser result = authService.updateProfile(sessionUser, " Drew Chen ", " 13900000003 ");

        assertEquals("Drew Chen", result.fullName());
        assertEquals("13900000003", result.phone());
        assertEquals(SessionRole.COURIER, result.role());
        verify(appUserRepository).updateProfile(3L, "Drew Chen", "13900000003");
    }

    /** 查询公开资料时 role 取会话角色，与账号曾注册角色无关。 */
    @Test
    void getUserUsesActiveSessionRole() {
        SessionUser sessionUser = new SessionUser(3L, SessionRole.CUSTOMER);
        when(appUserRepository.findById(3L)).thenReturn(Optional.of(storedUser(3L)));

        AuthUser result = authService.getUser(sessionUser);

        assertEquals(SessionRole.CUSTOMER, result.role());
    }

    /** 资料更新不得清空唯一登录手机号。 */
    @Test
    void rejectsBlankPhoneWhenUpdatingProfile() {
        SessionUser sessionUser = new SessionUser(3L, SessionRole.COURIER);
        when(appUserRepository.findById(3L)).thenReturn(Optional.of(storedUser(3L)));

        AuthException exception =
                assertThrows(AuthException.class, () -> authService.updateProfile(sessionUser, null, "   "));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verify(appUserRepository, never()).updateProfile(3L, "Drew Chen", "13800001003");
    }

    /** 手机号、密码与已拥有角色同时匹配才返回目标角色的会话用户。 */
    @Test
    void authenticatesWithMatchingPasswordAndOwnedRole() {
        when(appUserRepository.findByPhone("13800001003"))
                .thenReturn(Optional.of(storedUser(3L, "courier@quickbite.test", "13800001003")));
        when(passwordEncoder.matches("demo1234", "hashed-password")).thenReturn(true);
        when(appUserRepository.hasRole(3L, SessionRole.COURIER)).thenReturn(true);

        SessionUser result = authService.authenticate(" 13800001003 ", "demo1234", SessionRole.COURIER);

        assertEquals(new SessionUser(3L, SessionRole.COURIER), result);
    }

    /** 密码正确但账号未拥有所选角色时必须返回 401。 */
    @Test
    void rejectsUnassignedRoleOnLogin() {
        when(appUserRepository.findByPhone("13800001003"))
                .thenReturn(Optional.of(storedUser(3L, "courier@quickbite.test", "13800001003")));
        when(passwordEncoder.matches("demo1234", "hashed-password")).thenReturn(true);
        when(appUserRepository.hasRole(3L, SessionRole.MERCHANT)).thenReturn(false);

        AuthException exception = assertThrows(
                AuthException.class, () -> authService.authenticate("13800001003", "demo1234", SessionRole.MERCHANT));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status());
        assertEquals(40100, exception.code());
    }

    /** 错误密码必须返回统一 401 凭证无效错误。 */
    @Test
    void rejectsWrongPassword() {
        when(appUserRepository.findByPhone("13800001003"))
                .thenReturn(Optional.of(storedUser(3L, "courier@quickbite.test", "13800001003")));
        when(passwordEncoder.matches("wrong-pass", "hashed-password")).thenReturn(false);

        AuthException exception = assertThrows(
                AuthException.class, () -> authService.authenticate("13800001003", "wrong-pass", SessionRole.COURIER));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status());
        assertEquals(40100, exception.code());
    }

    /** 会话鉴权必须区分未登录、角色不符与骑手身份。 */
    @Test
    void enforcesSessionRoles() {
        AuthException missing = assertThrows(AuthException.class, () -> authService.requireCourierId(null));
        assertEquals(HttpStatus.UNAUTHORIZED, missing.status());

        MockHttpSession merchantSession = new MockHttpSession();
        merchantSession.setAttribute(SessionKeys.CURRENT_USER, new SessionUser(2L, SessionRole.MERCHANT));
        AuthException forbidden =
                assertThrows(AuthException.class, () -> authService.requireCourierId(merchantSession));
        assertEquals(HttpStatus.FORBIDDEN, forbidden.status());

        MockHttpSession courierSession = new MockHttpSession();
        courierSession.setAttribute(SessionKeys.CURRENT_USER, new SessionUser(3L, SessionRole.COURIER));
        assertEquals(3L, authService.requireCourierId(courierSession));

        MockHttpSession customerSession = new MockHttpSession();
        customerSession.setAttribute(SessionKeys.CURRENT_USER, new SessionUser(1L, SessionRole.CUSTOMER));
        assertEquals(1L, authService.requireCustomerId(customerSession));
        AuthException customerRoleRejected =
                assertThrows(AuthException.class, () -> authService.requireCustomerId(courierSession));
        assertEquals(HttpStatus.FORBIDDEN, customerRoleRejected.status());
    }

    /** 门店授权校验必须放行已授权门店并拒绝未授权门店。 */
    @Test
    void enforcesMerchantStoreAuthorization() {
        when(appUserRepository.hasMerchantStore(2L, 1L)).thenReturn(true);
        when(appUserRepository.hasMerchantStore(2L, 99L)).thenReturn(false);

        authService.requireMerchantStore(2L, 1L);

        AuthException exception = assertThrows(AuthException.class, () -> authService.requireMerchantStore(2L, 99L));
        assertEquals(HttpStatus.FORBIDDEN, exception.status());
        assertEquals(40300, exception.code());
    }

    /** BCrypt 编码器必须兼容 V4 种子脚本使用的 $2y$10$ 密码哈希。 */
    @Test
    void bcryptEncoderMatchesSeedPasswordHash() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        assertTrue(encoder.matches("demo1234", "$2y$10$Rts.gILzuh/TPbJYRJWu2Oi.AYMMttTuMlG4qQyJzBpPlCXiYLKbi"));
    }

    private static StoredUser storedUser(long userId) {
        return storedUser(userId, "existing@quickbite.test", "13800001003");
    }

    private static StoredUser storedUser(long userId, String email, String phone) {
        return new StoredUser(userId, email, "hashed-password", "Existing User", phone);
    }
}
