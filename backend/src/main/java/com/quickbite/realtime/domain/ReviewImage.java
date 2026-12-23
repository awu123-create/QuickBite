package com.quickbite.realtime.domain;

import java.time.Instant;

/**
 * 评价晒图的元数据，对应关系表 {@code review_image}。
 *
 * <p>一条评价可以包含多张晒图，通过订单 ID 关联评价。图片二进制保存在对象存储中，
 * 本记录只保存对象路径、展示顺序和写入时间。
 *
 * @param imageId 晒图记录 ID，由数据库生成的主键
 * @param orderId 所属评价对应的订单 ID，关联评价表主键
 * @param imageUrl 对象存储中的图片访问路径，最大长度 255 字符
 * @param sortOrder 图片在评价中的展示顺序，按前端提交的数组顺序写入
 * @param createdAt 图片元数据的写入时间
 */
public record ReviewImage(
        long imageId,
        long orderId,
        String imageUrl,
        int sortOrder,
        Instant createdAt
) {
}
