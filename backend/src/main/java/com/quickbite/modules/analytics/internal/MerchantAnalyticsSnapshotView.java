package com.quickbite.modules.analytics.internal;

import com.quickbite.modules.order.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 商家单店经营数据看板的聚合快照，聚合九类复杂 SQL 对应的只读结果。
 *
 * @param storeId 门店 ID
 * @param asOfDate 数据库会话时区下的统计基准业务日期
 * @param generatedAt 快照生成的 UTC 时间戳
 * @param sales 本店已付款订单汇总指标
 * @param customerSales 顾客消费排行（内连接）
 * @param unsoldItems 无有效付款销量的菜品（左外连接）
 * @param categoryHierarchy 分类与父分类名称（自连接）
 * @param itemRevenue 菜品销量与营收排行（聚合分组）
 * @param trend 近 30 日付款趋势与平均配送分钟数（日期时间函数）
 * @param aboveStoreAverageItems 售价高于本店均价的菜品（非相关子查询）
 * @param categoryPremiumItems 售价高于所属分类均价的菜品（相关子查询）
 * @param audiences 下单与评价顾客集合的并、交、差结果
 * @param fulfillmentOrders 最近已付款订单的多表履约概览
 * @param fullCoverageCustomers 买遍本店全部非空分类的顾客（关系除法）
 */
public record MerchantAnalyticsSnapshotView(
        long storeId,
        LocalDate asOfDate,
        Instant generatedAt,
        SalesSummary sales,
        List<CustomerSalesRow> customerSales,
        List<UnsoldItemRow> unsoldItems,
        List<CategoryHierarchyRow> categoryHierarchy,
        List<ItemRevenueRow> itemRevenue,
        DeliveryTrend trend,
        List<PricedItemRow> aboveStoreAverageItems,
        List<PricedItemRow> categoryPremiumItems,
        AudienceSets audiences,
        List<FulfillmentOrderRow> fulfillmentOrders,
        List<CustomerIdentityRow> fullCoverageCustomers) {

    /**
     * 本店已付款订单汇总指标。
     *
     * @param paidOrderCount 已付款及后续履约状态订单数
     * @param revenue 已付款总营收；无订单时为 0
     * @param averageOrderValue 客单价；无已付款订单时为 {@code null}
     */
    public record SalesSummary(long paidOrderCount, BigDecimal revenue, BigDecimal averageOrderValue) {}

    /**
     * 顾客消费排行行。
     *
     * @param userId 顾客用户 ID
     * @param customerName 顾客姓名
     * @param orderCount 已付款订单数
     * @param revenue 已付款消费总额
     */
    public record CustomerSalesRow(long userId, String customerName, long orderCount, BigDecimal revenue) {}

    /**
     * 无有效付款销量的菜品行。
     *
     * @param itemId 菜品 ID
     * @param itemName 菜品名称
     * @param categoryId 分类 ID
     * @param categoryName 分类名称
     */
    public record UnsoldItemRow(long itemId, String itemName, long categoryId, String categoryName) {}

    /**
     * 分类层级行。
     *
     * @param categoryId 分类 ID
     * @param categoryName 分类名称
     * @param parentId 父分类 ID；一级分类为 {@code null}
     * @param parentName 父分类名称；一级分类为 {@code null}
     */
    public record CategoryHierarchyRow(long categoryId, String categoryName, Long parentId, String parentName) {}

    /**
     * 菜品营收排行行。
     *
     * @param itemId 菜品 ID；菜品被物理删除后为 {@code null}
     * @param itemName 成交菜名快照
     * @param unitsSold 已付款成交份数
     * @param revenue 按成交单价快照汇总的营收
     */
    public record ItemRevenueRow(Long itemId, String itemName, long unitsSold, BigDecimal revenue) {}

    /**
     * 每日单量与营收趋势点。
     *
     * @param date 付款业务日期
     * @param orderCount 当日已付款订单数；无单日期为 0
     * @param revenue 当日已付款营收；无单日期为 0
     */
    public record DailyTrendPoint(LocalDate date, long orderCount, BigDecimal revenue) {}

    /**
     * 近 30 日趋势与平均配送效率。
     *
     * @param days 按日期升序排列的 30 个自然日数据点（无单日期补零）
     * @param completedDeliveryCount 近 30 天完成送达的订单数
     * @param averageDeliveryMinutes 取餐至送达平均分钟数；无样本时为 {@code null}
     */
    public record DeliveryTrend(
            List<DailyTrendPoint> days, long completedDeliveryCount, BigDecimal averageDeliveryMinutes) {}

    /**
     * 子查询菜品价格对比行。
     *
     * @param itemId 菜品 ID
     * @param itemName 菜品名称
     * @param categoryName 分类名称
     * @param price 当前售价
     */
    public record PricedItemRow(long itemId, String itemName, String categoryName, BigDecimal price) {}

    /**
     * 顾客身份摘要行。
     *
     * @param userId 顾客用户 ID
     * @param customerName 顾客姓名
     */
    public record CustomerIdentityRow(long userId, String customerName) {}

    /**
     * 下单与评价顾客集合运算结果。
     *
     * @param orderedOrReviewed 下单或评价顾客去重合集
     * @param orderedAndReviewed 既下单又评价顾客交集
     * @param orderedNotReviewed 下单未评价顾客差集
     */
    public record AudienceSets(
            List<CustomerIdentityRow> orderedOrReviewed,
            List<CustomerIdentityRow> orderedAndReviewed,
            List<CustomerIdentityRow> orderedNotReviewed) {}

    /**
     * 订单多表履约概览行。
     *
     * @param orderId 订单 ID
     * @param storeName 门店名称
     * @param customerName 顾客姓名
     * @param status 订单当前状态
     * @param totalAmount 订单总金额
     * @param paymentMethod 支付方式；未付款时为 {@code null}
     * @param courierName 骑手姓名；未分配骑手时为 {@code null}
     * @param pickedUpAt 取餐 UTC 时间；未取餐时为 {@code null}
     * @param deliveredAt 送达 UTC 时间；未送达时为 {@code null}
     * @param rating 评分；未评价时为 {@code null}
     */
    public record FulfillmentOrderRow(
            long orderId,
            String storeName,
            String customerName,
            OrderStatus status,
            BigDecimal totalAmount,
            String paymentMethod,
            String courierName,
            Instant pickedUpAt,
            Instant deliveredAt,
            Integer rating) {}
}
