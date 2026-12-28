package com.quickbite.modules.analytics.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 商家单店经营看板服务，在同一可重复读事务内聚合全部看板指标。
 */
@Service
public class MerchantAnalyticsService {

    private final MerchantAnalyticsRepository repository;

    /**
     * @param repository 看板只读查询仓储
     */
    public MerchantAnalyticsService(MerchantAnalyticsRepository repository) {
        this.repository = repository;
    }

    /**
     * 查询指定授权门店的完整经营看板快照。
     *
     * @param storeId 已完成授权校验的门店 ID
     * @return 九组经营指标聚合快照
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MerchantAnalyticsSnapshotView getDashboard(long storeId) {
        MerchantAnalyticsRepository.SalesQueryResult salesResult = repository.findSalesSummary(storeId);
        LocalDate asOfDate = salesResult.asOfDate();
        MerchantAnalyticsRepository.DeliveryAverage deliveryAverage = repository.findDeliveryAverage(storeId);

        return new MerchantAnalyticsSnapshotView(
                storeId,
                asOfDate,
                Instant.now(),
                salesResult.summary(),
                List.copyOf(repository.findCustomerSales(storeId)),
                List.copyOf(repository.findUnsoldItems(storeId)),
                List.copyOf(repository.findCategoryHierarchy(storeId)),
                List.copyOf(repository.findItemRevenue(storeId)),
                buildDeliveryTrend(asOfDate, repository.findDailySalesTrend(storeId), deliveryAverage),
                List.copyOf(repository.findAboveStoreAverageItems(storeId)),
                List.copyOf(repository.findCategoryPremiumItems(storeId)),
                new MerchantAnalyticsSnapshotView.AudienceSets(
                        List.copyOf(repository.findOrderedOrReviewedCustomers(storeId)),
                        List.copyOf(repository.findOrderedAndReviewedCustomers(storeId)),
                        List.copyOf(repository.findOrderedNotReviewedCustomers(storeId))),
                List.copyOf(repository.findFulfillmentOrders(storeId)),
                List.copyOf(repository.findFullCoverageCustomers(storeId)));
    }

    private static MerchantAnalyticsSnapshotView.DeliveryTrend buildDeliveryTrend(
            LocalDate asOfDate,
            List<MerchantAnalyticsSnapshotView.DailyTrendPoint> nonZeroDays,
            MerchantAnalyticsRepository.DeliveryAverage deliveryAverage) {
        Map<LocalDate, MerchantAnalyticsSnapshotView.DailyTrendPoint> byDate = new HashMap<>();
        for (MerchantAnalyticsSnapshotView.DailyTrendPoint point : nonZeroDays) {
            byDate.put(point.date(), point);
        }
        List<MerchantAnalyticsSnapshotView.DailyTrendPoint> days = new ArrayList<>(30);
        for (int offset = 29; offset >= 0; offset--) {
            LocalDate date = asOfDate.minusDays(offset);
            MerchantAnalyticsSnapshotView.DailyTrendPoint found = byDate.get(date);
            days.add(
                    found != null
                            ? found
                            : new MerchantAnalyticsSnapshotView.DailyTrendPoint(date, 0L, BigDecimal.ZERO));
        }
        return new MerchantAnalyticsSnapshotView.DeliveryTrend(
                List.copyOf(days), deliveryAverage.completedDeliveryCount(), deliveryAverage.averageDeliveryMinutes());
    }
}
