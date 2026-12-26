package com.quickbite.modules.delivery;

/**
 * 骑手待抢配送池的变更动作，用于说明配送池刷新信号产生的原因。
 */
public enum DeliveryPoolAction {
    /** 商家出餐后创建配送单，新任务进入待抢配送池。 */
    CREATED,

    /** 配送单已被某位骑手抢走，应从其他骑手的待抢池中移除。 */
    CLAIMED
}
