/*
 * 测试数据：
 * - 仓储返回门店 1 "QuickBite Central Kitchen"，关键词 "rice" 命中 Herb Chicken Rice。
 * - 城市与关键词输入包含首尾空白；非法场景使用长度 81 的关键词。
 *
 * 期望结果：
 * - 查询前裁剪城市与关键词，并把命中菜品附加到对应门店。
 * - 超长关键词在访问仓储前返回 400/40000。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 使用 Mockito 构造 StoreSearchRepository 替身并注入服务。
 * 2. 调用 search，断言规范化参数、结果组合与非法长度。
 * 3. 纯单元测试，不启动 Spring 上下文或连接 MySQL。
 */
package com.quickbite.modules.store.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.quickbite.platform.api.ApiException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/**
 * 验证搜店搜菜参数规范化与菜品命中结果组装。
 */
@ExtendWith(MockitoExtension.class)
class StoreSearchServiceTest {

    @Mock
    private StoreSearchRepository storeSearchRepository;

    private StoreSearchService storeSearchService;

    /** 初始化使用替身仓储的搜索服务。 */
    @BeforeEach
    void setUp() {
        storeSearchService = new StoreSearchService(storeSearchRepository);
    }

    /** 命中菜品的门店必须附带对应菜品摘要。 */
    @Test
    void attachesMatchingDishesToSearchResult() {
        StoreSearchDishView dish =
                new StoreSearchDishView(1L, "Herb Chicken Rice", new BigDecimal("32.00"), "/api/files/item.jpg");
        when(storeSearchRepository.findMatchingDishes("Shanghai", "rice")).thenReturn(Map.of(1L, List.of(dish)));
        when(storeSearchRepository.searchStores("Shanghai", "rice"))
                .thenReturn(List.of(new StoreSearchRepository.StoreRow(
                        1L,
                        "QuickBite Central Kitchen",
                        "Chinese",
                        "Fresh meals",
                        "/api/files/store.jpg",
                        "Shanghai",
                        "18 People Road",
                        "021-55501001",
                        "10:00-22:00",
                        true)));

        List<StoreSearchView> result = storeSearchService.search(" Shanghai ", " rice ");

        assertEquals(1, result.size());
        assertEquals(List.of(dish), result.getFirst().matchingItems());
    }

    /** 超长关键词必须在访问仓储前返回 400。 */
    @Test
    void rejectsOverlongKeywordBeforeQuery() {
        ApiException exception =
                assertThrows(ApiException.class, () -> storeSearchService.search(null, "x".repeat(81)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(storeSearchRepository);
    }
}
