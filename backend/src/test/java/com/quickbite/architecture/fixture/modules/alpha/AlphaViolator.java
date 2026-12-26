package com.quickbite.architecture.fixture.modules.alpha;

import com.quickbite.architecture.fixture.modules.beta.internal.BetaSecret;

/** 测试夹具：跨模块访问 beta 模块 internal 包的违规类。 */
public final class AlphaViolator {

    /** @return beta 模块内部值 */
    public String leak() {
        return new BetaSecret().value();
    }
}
