package com.quickbite.modules.courier.internal;

/**
 * 骑手资料部分更新请求，两个字段均可省略。
 *
 * @param vehicleType 新车型名称；省略时保持原车型
 * @param isAvailable 新听单状态；省略时保持原状态
 */
public record CourierUpdateRequest(String vehicleType, Boolean isAvailable) {}
