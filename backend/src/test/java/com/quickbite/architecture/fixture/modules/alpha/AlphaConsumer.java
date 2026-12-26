package com.quickbite.architecture.fixture.modules.alpha;

import com.quickbite.architecture.fixture.modules.alpha.internal.AlphaSecret;
import com.quickbite.architecture.fixture.modules.beta.BetaPublicApi;

/** 测试夹具：合法访问本模块 internal 与其他模块公开 API。 */
public final class AlphaConsumer {

    /** @return 本模块内部值与其他模块公开值的拼接 */
    public String read() {
        return new AlphaSecret().value() + new BetaPublicApi().name();
    }
}
