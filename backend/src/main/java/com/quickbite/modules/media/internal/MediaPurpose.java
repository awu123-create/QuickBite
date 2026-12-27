package com.quickbite.modules.media.internal;

/**
 * 上传接口允许的两种受控媒体用途。
 */
enum MediaPurpose {

    /** 商家为当前授权门店上传菜品图片。 */
    MENU_ITEM,

    /** 顾客为订单评价上传晒图。 */
    REVIEW
}
