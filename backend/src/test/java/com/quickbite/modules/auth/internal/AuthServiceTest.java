/*
 * 测试数据：
 * - 新骑手注册输入：email=" New@QuickBite.Test "、password="secret1234"、fullName=" Drew Chen "、
 *   phone=" 13800001003 "、vehicleType="ebike"。
 * - 顾客注册输入：email="   "、fullName=" Alex Customer "、phone=" 13800002002 "。
 * - 商家注册输入：email="merchant-new@quickbite.test"、fullName="Merchant Owner"、
 *   phone="13800002000"、
 *   storeName=" Test Kitchen "、storeCity="Shanghai"、storeAddress="100 Test Road"、
 *   storeLatitude=31.2304、storeLongitude=121.4737、
 *   storePhone="021-55502000"、storeOpeningHours="09:00-21:00"、storeCuisineType="Chinese"、
 *   storeDescription="   "。
 * - 仓储模拟：existsByPhone=false，insert 返回 userId=42；密码编码器返回 "hashed-password"。
 * - 重复手机号场景令 existsByPhone=true；非法车型场景使用 vehicleType="SKATEBOARD"。
 * - 登录场景：StoredUser(userId=3, email="courier@quickbite.test", passwordHash="hashed-password",
 *   fullName="Drew Chen", phone="13800001003", role=COURIER)。
 * - 会话场景：MockHttpSession 分别保存 CUSTOMER(1)、COURIER(3)、MERCHANT(2) 或为空。
 * - V4 种子哈希固定为 "$2y$10$Rts.gILzuh/TPbJYRJWu2Oi.AYMMttTuMlG4qQyJzBpPlCXiYLKbi"，对应明文 "demo1234"。
 *
 * 期望结果：
 * - 注册成功返回 SessionUser(42, COURIER)，写入手机号、可选邮箱、姓名、COURIER 角色与哈希密码，
 *   并调用骑手端口写入 EBIKE 且 isAvailable=true。
 * - 顾客注册以手机号建档、空邮箱写为 null，且不调用骑手或商家初始化端口；
 *   商家注册写入 MERCHANT 并创建首店与授权。
 * - 商家缺少首店必填字段返回 400，且不访问账户仓储或角色端口。
 * - 重复手机号抛出 409/40900 冲突；非法车型抛出 400/40000 参数错误且不写库。
 * - 手机号与正确密码登录返回 SessionUser(3, COURIER)；错误密码抛出 401/40100。
 * - 资料更新会裁剪姓名并更新唯一手机号；空白手机号返回 400。
 * - 会话角色与门店授权校验：缺失会话 401，非骑手/非顾客 403，未授权门店 403，已授权门店通过。
 * - BCryptPasswordEncoder 必须能校验 V4 种子中的 $2y$10$ 哈希与 "demo1234"。
 * - 共运行 13 个测试，期望 13 个通过。
 *
 * 测试过程：
 * 1. 使用 Mockito 构造 AppUserRepository、PasswordEncoder、骑手与商家注册端口替身。
 * 2. 直接调用 AuthService 注册、资料更新、登录、会话与门店授权方法并断言结果或异常状态码。
 * 3. 用真实 BCryptPasswordEncoder 校验 V4 种子哈希兼容性。
 * 本测试不启动 Spring 上下文，也不连接数据库。
 */
package com.quickbite.modules.auth.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 验证认证服务注册事务编排、凭证校验、Session 鉴权与 BCrypt 种子兼容性。
 */
class AuthServiceTest {

    private static final BigDecimal STORE_LATITUDE = new BigDecimal("31.2304000");
    private static final BigDecimal STORE_LONGITUDE = new BigDecimal("121.4737000");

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

    /** 骑手注册必须写入规范化账户并调用骑手端口创建初始档案。 */
    @Test
    void registersCourierAndCreatesInitialProfile() {
        when(appUserRepository.existsByPhone("13800001003")).thenReturn(false);
        when(passwordEncoder.encode("secret1234")).thenReturn("hashed-password");
        when(appUserRepository.insert(
                        "new@quickbite.test", "hashed-password", "Drew Chen", "13800001003", SessionRole.COURIER))
                .thenReturn(42L);

        SessionUser result = authService.registerCourier(
                " New@QuickBite.Test ", "secret1234", " Drew Chen ", " 13800001003 ", "ebike");

        assertEquals(new SessionUser(42L, SessionRole.COURIER), result);
        verify(appUserRepository)
                .insert("new@quickbite.test", "hashed-password", "Drew Chen", "13800001003", SessionRole.COURIER);
        verify(courierRegistrationPort).createCourier(42L, "EBIKE", true);
    }

    /** 已注册手机号必须返回 409 冲突且不写入任何表。 */
    @Test
    void rejectsDuplicatePhoneBeforeInsert() {
        when(appUserRepository.existsByPhone("13800001003")).thenReturn(true);

        AuthException exception = assertThrows(
                AuthException.class,
                () -> authService.registerCourier(
                        "used@quickbite.test", "secret1234", "Drew Chen", "13800001003", "BICYCLE"));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
        verify(appUserRepository, never())
                .insert(
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());
        verifyNoInteractions(courierRegistrationPort);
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
        verifyNoInteractions(courierRegistrationPort);
        verifyNoInteractions(merchantRegistrationPort);
    }

    /** 顾客注册必须写入 CUSTOMER 账户且不初始化骑手或商家资料。 */
    @Test
    void registersCustomerWithoutRoleProfile() {
        when(appUserRepository.existsByPhone("13800002002")).thenReturn(false);
        when(passwordEncoder.encode("secret1234")).thenReturn("hashed-password");
        when(appUserRepository.insert(null, "hashed-password", "Alex Customer", "13800002002", SessionRole.CUSTOMER))
                .thenReturn(43L);

        SessionUser result = authService.registerCustomer("   ", "secret1234", " Alex Customer ", " 13800002002 ");

        assertEquals(new SessionUser(43L, SessionRole.CUSTOMER), result);
        verify(appUserRepository).insert(null, "hashed-password", "Alex Customer", "13800002002", SessionRole.CUSTOMER);
        verifyNoInteractions(courierRegistrationPort, merchantRegistrationPort);
    }

    /** 商家注册必须写入 MERCHANT 账户并创建首店与授权。 */
    @Test
    void registersMerchantAndCreatesInitialStore() {
        when(appUserRepository.existsByPhone("13800002000")).thenReturn(false);
        when(passwordEncoder.encode("secret1234")).thenReturn("hashed-password");
        when(appUserRepository.insert(
                        "merchant-new@quickbite.test",
                        "hashed-password",
                        "Merchant Owner",
                        "13800002000",
                        SessionRole.MERCHANT))
                .thenReturn(44L);
        when(merchantRegistrationPort.createMerchantStore(
                        44L,
                        "Test Kitchen",
                        "Shanghai",
                        "100 Test Road",
                        STORE_LATITUDE,
                        STORE_LONGITUDE,
                        "021-55502000",
                        "09:00-21:00",
                        "Chinese",
                        null))
                .thenReturn(5L);

        SessionUser result = authService.registerMerchant(
                " Merchant-New@QuickBite.Test ",
                "secret1234",
                " Merchant Owner ",
                " 13800002000 ",
                " Test Kitchen ",
                " Shanghai ",
                " 100 Test Road ",
                new BigDecimal("31.2304"),
                new BigDecimal("121.4737"),
                " 021-55502000 ",
                " 09:00-21:00 ",
                " Chinese ",
                "   ");

        assertEquals(new SessionUser(44L, SessionRole.MERCHANT), result);
        verify(merchantRegistrationPort)
                .createMerchantStore(
                        44L,
                        "Test Kitchen",
                        "Shanghai",
                        "100 Test Road",
                        STORE_LATITUDE,
                        STORE_LONGITUDE,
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
                        new BigDecimal("31.2304"),
                        new BigDecimal("121.4737"),
                        "021-55502000",
                        "09:00-21:00",
                        null,
                        null));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(appUserRepository, passwordEncoder, courierRegistrationPort, merchantRegistrationPort);
    }

    /** 资料更新必须裁剪姓名并更新唯一手机号。 */
    @Test
    void updatesProfileAndNormalizesPhone() {
        when(appUserRepository.findById(3L))
                .thenReturn(Optional.of(new StoredUser(
                        3L,
                        "courier@quickbite.test",
                        "hashed-password",
                        "Old Name",
                        "13800001003",
                        SessionRole.COURIER)));
        when(appUserRepository.updateProfile(3L, "Drew Chen", "13900000003"))
                .thenReturn(Optional.of(new StoredUser(
                        3L,
                        "courier@quickbite.test",
                        "hashed-password",
                        "Drew Chen",
                        "13900000003",
                        SessionRole.COURIER)));

        AuthUser result = authService.updateProfile(3L, " Drew Chen ", " 13900000003 ");

        assertEquals("Drew Chen", result.fullName());
        assertEquals("13900000003", result.phone());
        verify(appUserRepository).updateProfile(3L, "Drew Chen", "13900000003");
    }

    /** 资料更新不得清空唯一登录手机号。 */
    @Test
    void rejectsBlankPhoneWhenUpdatingProfile() {
        when(appUserRepository.findById(3L))
                .thenReturn(Optional.of(new StoredUser(
                        3L,
                        "courier@quickbite.test",
                        "hashed-password",
                        "Drew Chen",
                        "13800001003",
                        SessionRole.COURIER)));

        AuthException exception = assertThrows(AuthException.class, () -> authService.updateProfile(3L, null, "   "));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verify(appUserRepository, never()).updateProfile(3L, "Drew Chen", "13800001003");
    }

    /** 正确手机号与密码必须返回包含角色的会话用户。 */
    @Test
    void authenticatesWithMatchingPassword() {
        when(appUserRepository.findByPhone("13800001003"))
                .thenReturn(Optional.of(new StoredUser(
                        3L,
                        "courier@quickbite.test",
                        "hashed-password",
                        "Drew Chen",
                        "13800001003",
                        SessionRole.COURIER)));
        when(passwordEncoder.matches("demo1234", "hashed-password")).thenReturn(true);

        SessionUser result = authService.authenticate(" 13800001003 ", "demo1234");

        assertEquals(new SessionUser(3L, SessionRole.COURIER), result);
    }

    /** 错误密码必须返回统一 401 凭证无效错误。 */
    @Test
    void rejectsWrongPassword() {
        when(appUserRepository.findByPhone("13800001003"))
                .thenReturn(Optional.of(new StoredUser(
                        3L,
                        "courier@quickbite.test",
                        "hashed-password",
                        "Drew Chen",
                        "13800001003",
                        SessionRole.COURIER)));
        when(passwordEncoder.matches("wrong-pass", "hashed-password")).thenReturn(false);

        AuthException exception =
                assertThrows(AuthException.class, () -> authService.authenticate("13800001003", "wrong-pass"));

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
}
