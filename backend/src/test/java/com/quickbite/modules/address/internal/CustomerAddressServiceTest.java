/*
 * 测试数据：
 * - 顾客 1 在新增首个地址时 hasAny=false。
 * - 地址坐标固定为纬度 31.2331000、经度 121.4669000。
 * - 顾客 1 在新增显式默认地址时原默认地址 1 需要取消默认。
 * - 删除默认地址 9 后，仓储返回最近剩余地址 1。
 *
 * 期望结果：
 * - 首个地址即使不传 isDefault 也以默认标记写入。
 * - 显式 isDefault=true 创建前执行 clearDefaults。
 * - 删除默认地址 9 后调用 markDefault(1,1)，并返回剩余列表。
 * - 共运行 3 个测试，期望 3 个通过。
 *
 * 测试过程：
 * 1. 使用 Mockito 构造 CustomerAddressRepository 替身并注入服务。
 * 2. 模拟首个地址、显式默认地址与默认地址删除三类场景。
 * 3. 断言仓储调用与 default 提升结果，不启动 Spring 或 MySQL。
 */
package com.quickbite.modules.address.internal;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * 验证地址簿新增与删除过程中的默认地址规则。
 */
@ExtendWith(MockitoExtension.class)
class CustomerAddressServiceTest {

    private static final BigDecimal LATITUDE = new BigDecimal("31.2331000");
    private static final BigDecimal LONGITUDE = new BigDecimal("121.4669000");

    @Mock
    private CustomerAddressRepository customerAddressRepository;

    private CustomerAddressService customerAddressService;

    /** 初始化使用替身仓储的地址服务。 */
    @BeforeEach
    void setUp() {
        customerAddressService = new CustomerAddressService(customerAddressRepository);
    }

    /** 首个地址必须自动设为默认。 */
    @Test
    void makesFirstAddressDefault() {
        when(customerAddressRepository.hasAny(1L)).thenReturn(false);
        when(customerAddressRepository.insert(
                        1L,
                        "Home",
                        "Alex Morgan",
                        "13800001001",
                        "Shanghai",
                        "88 West Road",
                        LATITUDE,
                        LONGITUDE,
                        true))
                .thenReturn(9L);
        when(customerAddressRepository.findOwned(1L, 9L)).thenReturn(Optional.of(address(9L, true)));

        CustomerAddressView created = customerAddressService.create(
                1L,
                new CustomerAddressCreateRequest(
                        " Home ",
                        " Alex Morgan ",
                        " 13800001001 ",
                        " Shanghai ",
                        " 88 West Road ",
                        LATITUDE,
                        LONGITUDE,
                        null));

        assertTrue(created.isDefault());
        verify(customerAddressRepository)
                .insert(
                        1L,
                        "Home",
                        "Alex Morgan",
                        "13800001001",
                        "Shanghai",
                        "88 West Road",
                        LATITUDE,
                        LONGITUDE,
                        true);
    }

    /** 显式默认地址必须先清除同用户旧默认标记。 */
    @Test
    void clearsPreviousDefaultForExplicitDefaultAddress() {
        when(customerAddressRepository.insert(
                        1L,
                        "Work",
                        "Alex Morgan",
                        "13800001001",
                        "Shanghai",
                        "16 Century Avenue",
                        LATITUDE,
                        LONGITUDE,
                        true))
                .thenReturn(9L);
        when(customerAddressRepository.findOwned(1L, 9L)).thenReturn(Optional.of(address(9L, true)));

        customerAddressService.create(
                1L,
                new CustomerAddressCreateRequest(
                        "Work",
                        "Alex Morgan",
                        "13800001001",
                        "Shanghai",
                        "16 Century Avenue",
                        LATITUDE,
                        LONGITUDE,
                        true));

        verify(customerAddressRepository).clearDefaults(1L);
        verify(customerAddressRepository)
                .insert(
                        1L,
                        "Work",
                        "Alex Morgan",
                        "13800001001",
                        "Shanghai",
                        "16 Century Avenue",
                        LATITUDE,
                        LONGITUDE,
                        true);
    }

    /** 删除默认地址后必须提升最近剩余地址为默认。 */
    @Test
    void promotesLatestRemainingAddressAfterDeletingDefault() {
        when(customerAddressRepository.findOwned(1L, 9L)).thenReturn(Optional.of(address(9L, true)));
        when(customerAddressRepository.deleteOwned(1L, 9L)).thenReturn(1);
        when(customerAddressRepository.findLatestOwnedId(1L)).thenReturn(Optional.of(1L));
        when(customerAddressRepository.listByUser(1L)).thenReturn(List.of(address(1L, true)));

        List<CustomerAddressView> remaining = customerAddressService.delete(1L, 9L);

        assertTrue(remaining.getFirst().isDefault());
        verify(customerAddressRepository).markDefault(1L, 1L);
    }

    private static CustomerAddressView address(long addressId, boolean isDefault) {
        Instant now = Instant.parse("2026-12-27T05:00:00Z");
        return new CustomerAddressView(
                addressId,
                "Home",
                "Alex Morgan",
                "13800001001",
                "Shanghai",
                "88 West Road",
                LATITUDE,
                LONGITUDE,
                isDefault,
                now.minusSeconds(60),
                now);
    }
}
