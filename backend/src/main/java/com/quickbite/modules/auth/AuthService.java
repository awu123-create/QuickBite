package com.quickbite.modules.auth;

import com.quickbite.modules.auth.internal.AppUserRepository;
import com.quickbite.modules.auth.internal.AuthException;
import com.quickbite.modules.auth.internal.StoredUser;
import com.quickbite.platform.session.SessionKeys;
import com.quickbite.platform.session.SessionRole;
import com.quickbite.platform.session.SessionUser;
import jakarta.servlet.http.HttpSession;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 账户注册、登录校验与跨模块统一的 Session 用户/角色鉴权服务。
 */
@Service
public class AuthService {

    private static final int MAX_EMAIL_LENGTH = 120;
    private static final int MAX_FULL_NAME_LENGTH = 80;
    private static final int MAX_PHONE_LENGTH = 30;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_LENGTH = 72;
    private static final Set<String> SUPPORTED_VEHICLE_TYPES = Set.of("BICYCLE", "EBIKE", "MOTORCYCLE");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid phone or password.";

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final CourierRegistrationPort courierRegistrationPort;
    private final MerchantRegistrationPort merchantRegistrationPort;

    /**
     * 构造认证服务。
     *
     * @param appUserRepository 用户账户持久化仓储
     * @param passwordEncoder BCrypt 密码编码器
     * @param courierRegistrationPort 骑手档案写入端口
     * @param merchantRegistrationPort 商家首店与授权写入端口
     */
    public AuthService(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            CourierRegistrationPort courierRegistrationPort,
            MerchantRegistrationPort merchantRegistrationPort) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.courierRegistrationPort = courierRegistrationPort;
        this.merchantRegistrationPort = merchantRegistrationPort;
    }

    /**
     * 注册或为顾客角色补绑账号并建立顾客会话快照。
     *
     * @param email 可选联系邮箱；空白值写为 {@code null}
     * @param rawPassword 明文密码，长度 8 至 72 个字符
     * @param fullName 用户姓名，去除首尾空白后长度不超过 80
     * @param phone 唯一登录手机号，必填；去除首尾空白且长度不超过 30
     * @return 注册/补绑结果，含当前角色为 {@code CUSTOMER} 的会话快照与是否新增角色关系
     */
    @Transactional
    public RegistrationResult registerCustomer(String email, String rawPassword, String fullName, String phone) {
        AccountFields account = normalizeAccount(email, rawPassword, fullName, phone);
        return registerOrAttach(account, SessionRole.CUSTOMER, userId -> {});
    }

    /**
     * 在同一事务内注册或补绑骑手角色；新增角色关系且尚无骑手档案时创建骑手档案。
     *
     * @param email 可选联系邮箱；空白值写为 {@code null}
     * @param rawPassword 明文密码，长度 8 至 72 个字符
     * @param fullName 用户姓名，去除首尾空白后长度不超过 80
     * @param phone 唯一登录手机号，必填；去除首尾空白且长度不超过 30
     * @param vehicleType 初始车型，仅允许 {@code BICYCLE}、{@code EBIKE}、{@code MOTORCYCLE}
     * @return 注册/补绑结果，含当前角色为 {@code COURIER} 的会话快照
     */
    @Transactional
    public RegistrationResult registerCourier(
            String email, String rawPassword, String fullName, String phone, String vehicleType) {
        AccountFields account = normalizeAccount(email, rawPassword, fullName, phone);
        String normalizedVehicleType = requireVehicleType(vehicleType);
        return registerOrAttach(account, SessionRole.COURIER, userId -> {
            if (!courierRegistrationPort.hasCourier(userId)) {
                courierRegistrationPort.createCourier(userId, normalizedVehicleType, true);
            }
        });
    }

    /**
     * 在同一事务内注册或补绑商家角色；新增角色关系时按表单创建门店并写入授权。
     *
     * @param email 可选联系邮箱；空白值写为 {@code null}
     * @param rawPassword 明文密码
     * @param fullName 商家姓名
     * @param phone 唯一登录手机号，必填
     * @param storeName 首店名称
     * @param storeCity 首店城市
     * @param storeAddress 首店街道地址
     * @param storePhone 首店联系电话
     * @param storeOpeningHours 首店营业时间
     * @param storeCuisineType 首店菜系，可为空
     * @param storeDescription 首店简介，可为空
     * @return 注册/补绑结果，含当前角色为 {@code MERCHANT} 的会话快照
     */
    @Transactional
    public RegistrationResult registerMerchant(
            String email,
            String rawPassword,
            String fullName,
            String phone,
            String storeName,
            String storeCity,
            String storeAddress,
            String storePhone,
            String storeOpeningHours,
            String storeCuisineType,
            String storeDescription) {
        AccountFields account = normalizeAccount(email, rawPassword, fullName, phone);
        String normalizedStoreName = requireBoundedText(storeName, "storeName", 120);
        String normalizedStoreCity = requireBoundedText(storeCity, "storeCity", 60);
        String normalizedStoreAddress = requireBoundedText(storeAddress, "storeAddress", 255);
        String normalizedStorePhone = requireBoundedText(storePhone, "storePhone", MAX_PHONE_LENGTH);
        String normalizedOpeningHours = requireBoundedText(storeOpeningHours, "storeOpeningHours", 80);
        String normalizedCuisineType = normalizeOptionalBoundedText(storeCuisineType, "storeCuisineType", 60);
        String normalizedDescription = normalizeOptionalBoundedText(storeDescription, "storeDescription", 500);

        return registerOrAttach(
                account,
                SessionRole.MERCHANT,
                userId -> merchantRegistrationPort.createMerchantStore(
                        userId,
                        normalizedStoreName,
                        normalizedStoreCity,
                        normalizedStoreAddress,
                        normalizedStorePhone,
                        normalizedOpeningHours,
                        normalizedCuisineType,
                        normalizedDescription));
    }

    /**
     * 校验手机号、密码与目标角色归属后返回绑定该当前角色的会话用户。
     *
     * @param phone 唯一登录手机号
     * @param rawPassword 明文密码
     * @param role 登录入口选择的角色，必须已记录在该账号的 {@code user_role} 中
     * @return 以该角色为当前会话角色的会话用户快照
     */
    @Transactional(readOnly = true)
    public SessionUser authenticate(String phone, String rawPassword, SessionRole role) {
        String normalizedPhone = requirePhone(phone);
        if (rawPassword == null || rawPassword.isBlank()) {
            throw AuthException.badRequest("password is required.");
        }
        if (role == null) {
            throw AuthException.badRequest("role is required.");
        }
        StoredUser user = appUserRepository
                .findByPhone(normalizedPhone)
                .orElseThrow(() -> AuthException.unauthorized(INVALID_CREDENTIALS_MESSAGE));
        if (!passwordEncoder.matches(rawPassword, user.passwordHash())
                || !appUserRepository.hasRole(user.userId(), role)) {
            throw AuthException.unauthorized(INVALID_CREDENTIALS_MESSAGE);
        }
        return new SessionUser(user.userId(), role);
    }

    /**
     * 读取当前请求会话中的登录用户，未登录时返回 401。
     *
     * @param session 当前请求的 HttpSession，可为 {@code null}
     * @return 当前登录用户快照
     */
    public SessionUser requireCurrentUser(HttpSession session) {
        if (session == null) {
            throw AuthException.unauthorized("Login is required.");
        }
        Object attribute = session.getAttribute(SessionKeys.CURRENT_USER);
        if (attribute instanceof SessionUser user) {
            return user;
        }
        throw AuthException.unauthorized("Login is required.");
    }

    /**
     * 要求当前会话为已登录骑手并返回其用户 ID，供骑手端 Controller 与 SSE 鉴权使用。
     *
     * @param session 当前请求的 HttpSession
     * @return 骑手用户 ID
     */
    public long requireCourierId(HttpSession session) {
        SessionUser user = requireCurrentUser(session);
        if (user.role() != SessionRole.COURIER) {
            throw AuthException.forbidden("Courier role is required.");
        }
        return user.userId();
    }

    /**
     * 要求当前会话为已登录顾客并返回其用户 ID，供顾客追踪与评价接口鉴权使用。
     *
     * @param session 当前请求的 HttpSession
     * @return 顾客用户 ID
     */
    public long requireCustomerId(HttpSession session) {
        SessionUser user = requireCurrentUser(session);
        if (user.role() != SessionRole.CUSTOMER) {
            throw AuthException.forbidden("Customer role is required.");
        }
        return user.userId();
    }

    /**
     * 要求当前会话为已登录商家并返回其用户 ID。
     *
     * @param session 当前请求的 HttpSession
     * @return 商家用户 ID
     */
    public long requireMerchantId(HttpSession session) {
        SessionUser user = requireCurrentUser(session);
        if (user.role() != SessionRole.MERCHANT) {
            throw AuthException.forbidden("Merchant role is required.");
        }
        return user.userId();
    }

    /**
     * 校验商家用户是否拥有指定门店的管理授权。
     *
     * @param userId 当前商家用户 ID
     * @param storeId 目标门店 ID
     */
    @Transactional(readOnly = true)
    public void requireMerchantStore(long userId, long storeId) {
        if (userId <= 0) {
            throw AuthException.badRequest("Invalid userId.");
        }
        if (storeId <= 0) {
            throw AuthException.badRequest("Invalid storeId.");
        }
        if (!appUserRepository.hasMerchantStore(userId, storeId)) {
            throw AuthException.forbidden("Store access is denied.");
        }
    }

    /**
     * 查询当前会话用户的公开资料快照，角色取当前会话角色。
     *
     * @param sessionUser 当前会话用户
     * @return 用户资料快照
     */
    @Transactional(readOnly = true)
    public AuthUser getUser(SessionUser sessionUser) {
        if (sessionUser == null || sessionUser.userId() <= 0) {
            throw AuthException.unauthorized("Session user is unavailable.");
        }
        return appUserRepository
                .findById(sessionUser.userId())
                .map(stored -> stored.toAuthUser(sessionUser.role()))
                .orElseThrow(() -> AuthException.unauthorized("Session user is unavailable."));
    }

    /**
     * 更新当前用户姓名与手机号；省略字段时保持原值。
     *
     * @param sessionUser 当前会话用户
     * @param fullName 新姓名；为 {@code null} 时保持原值
     * @param phone 新唯一手机号；为 {@code null} 时保持原值，空白字符串返回 400
     * @return 更新后的公开用户资料
     */
    @Transactional
    public AuthUser updateProfile(SessionUser sessionUser, String fullName, String phone) {
        if (sessionUser == null || sessionUser.userId() <= 0) {
            throw AuthException.unauthorized("Session user is unavailable.");
        }
        long userId = sessionUser.userId();
        StoredUser current = appUserRepository
                .findById(userId)
                .orElseThrow(() -> AuthException.unauthorized("Session user is unavailable."));
        String nextFullName =
                fullName == null ? current.fullName() : requireBoundedText(fullName, "fullName", MAX_FULL_NAME_LENGTH);
        String nextPhone = phone == null ? current.phone() : requirePhone(phone);
        try {
            return appUserRepository
                    .updateProfile(userId, nextFullName, nextPhone)
                    .map(stored -> stored.toAuthUser(sessionUser.role()))
                    .orElseThrow(() -> AuthException.unauthorized("Session user is unavailable."));
        } catch (DuplicateKeyException exception) {
            throw AuthException.conflict("Phone number is already registered.");
        }
    }

    private AccountFields normalizeAccount(String email, String rawPassword, String fullName, String phone) {
        String normalizedEmail = normalizeOptionalEmail(email);
        validatePassword(rawPassword);
        String normalizedFullName = requireBoundedText(fullName, "fullName", MAX_FULL_NAME_LENGTH);
        String normalizedPhone = requirePhone(phone);
        return new AccountFields(normalizedEmail, rawPassword, normalizedFullName, normalizedPhone);
    }

    /**
     * 新手机号创建账户并写入首个角色；已有手机号校验密码后为同一账户补绑角色。
     *
     * <p>已拥有目标角色时不重复执行角色档案或门店创建回调，直接返回幂等会话结果。
     */
    private RegistrationResult registerOrAttach(
            AccountFields account, SessionRole role, Consumer<Long> createRoleProfile) {
        Optional<StoredUser> existing = appUserRepository.findByPhone(account.phone());
        long userId;
        if (existing.isPresent()) {
            StoredUser current = existing.get();
            if (!passwordEncoder.matches(account.rawPassword(), current.passwordHash())) {
                throw AuthException.unauthorized(INVALID_CREDENTIALS_MESSAGE);
            }
            userId = current.userId();
        } else {
            String passwordHash = passwordEncoder.encode(account.rawPassword());
            try {
                userId = appUserRepository.insert(account.email(), passwordHash, account.fullName(), account.phone());
            } catch (DuplicateKeyException exception) {
                throw AuthException.conflict("Phone number is already registered.");
            }
        }

        boolean created = appUserRepository.insertRoleIfAbsent(userId, role);
        if (created) {
            createRoleProfile.accept(userId);
        }
        return new RegistrationResult(new SessionUser(userId, role), created);
    }

    private static String normalizeOptionalEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > MAX_EMAIL_LENGTH) {
            throw AuthException.badRequest("email must be at most " + MAX_EMAIL_LENGTH + " characters.");
        }
        if (!EMAIL_PATTERN.matcher(normalized).matches()) {
            throw AuthException.badRequest("email format is invalid.");
        }
        return normalized;
    }

    private static void validatePassword(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw AuthException.badRequest("password is required.");
        }
        if (rawPassword.length() < MIN_PASSWORD_LENGTH || rawPassword.length() > MAX_PASSWORD_LENGTH) {
            throw AuthException.badRequest(
                    "password length must be between " + MIN_PASSWORD_LENGTH + " and " + MAX_PASSWORD_LENGTH + ".");
        }
    }

    private static String requireBoundedText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw AuthException.badRequest(fieldName + " is required.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw AuthException.badRequest(fieldName + " must be at most " + maxLength + " characters.");
        }
        return trimmed;
    }

    private static String requirePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            throw AuthException.badRequest("phone is required.");
        }
        String trimmed = phone.trim();
        if (trimmed.length() > MAX_PHONE_LENGTH) {
            throw AuthException.badRequest("phone must be at most " + MAX_PHONE_LENGTH + " characters.");
        }
        return trimmed;
    }

    private static String normalizeOptionalBoundedText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw AuthException.badRequest(fieldName + " must be at most " + maxLength + " characters.");
        }
        return trimmed;
    }

    private static String requireVehicleType(String vehicleType) {
        if (vehicleType == null || vehicleType.isBlank()) {
            throw AuthException.badRequest("vehicleType is required for courier registration.");
        }
        String normalized = vehicleType.trim().toUpperCase(Locale.ROOT);
        if (!SUPPORTED_VEHICLE_TYPES.contains(normalized)) {
            throw AuthException.badRequest("Unsupported vehicle type.");
        }
        return normalized;
    }

    private record AccountFields(String email, String rawPassword, String fullName, String phone) {}

    /**
     * 注册或角色补绑结果。
     *
     * @param sessionUser 本次建立会话的用户快照，角色为请求目标角色
     * @param created 是否新建了 {@code user_role} 角色关系；已拥有该角色时为 {@code false}
     */
    public record RegistrationResult(SessionUser sessionUser, boolean created) {
        public RegistrationResult {
            if (sessionUser == null) {
                throw new IllegalArgumentException("sessionUser must not be null.");
            }
        }
    }
}
