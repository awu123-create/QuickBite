package com.quickbite.modules.review.internal;

import java.util.List;

/**
 * 订单送达后的评价与多图元数据提交请求。
 *
 * @param rating 星级评分，范围 1 至 5
 * @param comment 文字评价，可为 {@code null}，最长 500 字符
 * @param imageUrls 已上传到受控对象前缀的图片路径，0 至 6 张
 */
public record ReviewCreateRequest(Integer rating, String comment, List<String> imageUrls) {}
