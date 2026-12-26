package com.quickbite.modules.review.internal;

import java.time.Instant;
import java.util.List;

/**
 * 已提交评价的对外快照。
 *
 * @param orderId 被评价订单 ID
 * @param rating 星级评分
 * @param comment 文字评价，可为 {@code null}
 * @param imageUrls 按展示顺序排列的图片路径
 * @param createdAt 评价提交时间
 */
public record ReviewView(long orderId, int rating, String comment, List<String> imageUrls, Instant createdAt) {}
