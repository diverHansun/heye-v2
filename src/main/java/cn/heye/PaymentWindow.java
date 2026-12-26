package cn.heye;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 下单时固定付款期限。修改配置不会改变已生成订单的截止时间。 */
@Component
class PaymentWindow {
    final int minutes;
    final long millis;

    PaymentWindow(@Value("${heye.payment-timeout-minutes:30}") int minutes) {
        if (minutes < 1) throw new IllegalArgumentException("付款时限至少为 1 分钟");
        this.minutes = minutes;
        this.millis = Duration.ofMinutes(minutes).toMillis();
    }
}
