package com.quickbite.modules.auth;

import com.quickbite.modules.auth.internal.AppUserRepository;
import com.quickbite.modules.auth.internal.AuthException;
import com.quickbite.modules.auth.internal.StoredUser;
import com.quickbite.platform.session.SessionKeys;
import com.quickbite.platform.session.SessionRole;
import com.quickbite.platform.session.SessionUser;
import jakarta.servlet.http.HttpSession;
import java.util.Locale;
import java.util.Set;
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
    private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid email or password.";

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final CourierRegistrationPort courierRegistrationPort;

    /**
     * 构造认证服务。
     *
     * @param appUserRepository 用户账户持久化仓储
     * @param passwordEncoder BCrypt 密码编码器
     * @param courierRegistrationPort 骑手档案写入端口
     */
    public AuthService(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            CourierRegistrationPort courierRegistrationPort) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.courierRegistrationPort = courierRegistrationPort;
    }

    /**
     * 在同一事务内创建骑手账户与初始骑手档案。
     *
     * @param email 登录邮箱，去除首尾空白后不区分大小写
     * @param rawPassword 明文密码，长度 8 至 72 个字符
     * @param fullName 用户姓名，去除首尾空白后长度不超过 80
     * @param phone 联系电话，可为空；非空时去除首尾空白且长度不超过 30
     * @param vehicleType 初始车型，仅允许 {@code BICYCLE}、{@code EBIKE}、{@code MOTORCYCLE}
     * @return 新建骑手的会话用户快照，角色固定为 {@code COURIER}
     */
    @Transactional
    public SessionUser registerCourier(
            String email, String rawPassword, String fullName, String phone, String vehicleType) {
        String normalizedEmail = normalizeEmail(email);
        validatePassword(rawPassword);
        String normalizedFullName = requireBoundedText(fullName, "fullName", MAX_FULL_NAME_LENGTH);
        String normalizedPhone = normalizeOptionalPhone(phone);
        String normalizedVehicleType = requireVehicleType(vehicleType);

        if (appUserRepository.existsByEmail(normalizedEmail)) {
            throw AuthException.conflict("Email is already registered.");
        }

        String passwordHash = passwordEncoder.encode(rawPassword);
        long userId;
        try {
            userId = appUserRepository.insert(
                    normalizedEmail, passwordHash, normalizedFullName, normalizedPhone, SessionRole.COURIER);
        } catch (DuplicateKeyException exception) {
            throw AuthException.conflict("Email is already registered.");
        }
        courierRegistrationPort.createCourier(userId, normalizedVehicleType, true);
        return new SessionUser(userId, SessionRole.COURIER);
    }

    /**
     * 校验邮箱与密码并返回登录用户。
     *
     * @param email 登录邮箱
     * @param rawPassword 明文密码
     * @return 登录成功后的会话用户快照
     */
    @Transactional(readOnly = true)
    public SessionUser authenticate(String email, String rawPassword) {
        String normalizedEmail = normalizeEmail(email);
        if (rawPassword == null || rawPassword.isBlank()) {
            throw AuthException.badRequest("password is required.");
        }
        StoredUser user = appUserRepository
                .findByEmail(normalizedEmail)
                .orElseThrow(() -> AuthException.unauthorized(INVALID_CREDENTIALS_MESSAGE));
        if (!passwordEncoder.matches(rawPassword, user.passwordHash())) {
            throw AuthException.unauthorized(INVALID_CREDENTIALS_MESSAGE);
        }
        return new SessionUser(user.userId(), user.role());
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
     * 查询当前登录用户的公开资料快照，不包含密码哈希。
     *
     * @param userId 用户 ID
     * @return 用户资料快照
     */
    @Transactional(readOnly = true)
    public AuthUser getUser(long userId) {
        if (userId <= 0) {
            throw AuthException.unauthorized("Session user is unavailable.");
        }
        return appUserRepository
                .findById(userId)
                .map(StoredUser::toAuthUser)
                .orElseThrow(() -> AuthException.unauthorized("Session user is unavailable."));
    }

    private static String normalizeEmail(String email) {
        String normalized = requireBoundedText(email, "email", MAX_EMAIL_LENGTH).toLowerCase(Locale.ROOT);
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

    private static String normalizeOptionalPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String trimmed = phone.trim();
        if (trimmed.length() > MAX_PHONE_LENGTH) {
            throw AuthException.badRequest("phone must be at most " + MAX_PHONE_LENGTH + " characters.");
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
}
