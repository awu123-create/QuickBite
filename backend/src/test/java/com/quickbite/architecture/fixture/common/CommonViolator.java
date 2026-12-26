package com.quickbite.architecture.fixture.common;

import com.quickbite.architecture.fixture.modules.beta.internal.BetaSecret;

/** 测试夹具：非模块包访问模块 internal 的违规类。 */
public final class CommonViolator {

    /** @return beta 模块内部值 */
    public String leak() {
        return new BetaSecret().value();
    }
}
