package com.quickbite.realtime.domain;

import java.time.Instant;

/**
 * 顾客对已完成订单的评价，对应关系表 {@code review}。
 *
 * <p>每个已送达订单最多对应一条评价，因此订单 ID 同时作为评价表主键。
 *
 * @param orderId 被评价订单的 ID，主键并关联订单表
 * @param rating 星级评分，业务取值范围为 1 至 5
 * @param comment 文字评价，允许为 {@code null}，最大长度 500 字符
 * @param createdAt 评价提交时间
 */
public record Review(
        long orderId,
        int rating,
        String comment,
        Instant createdAt
) {
}
