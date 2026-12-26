package cn.heye.dto.request;

import static cn.heye.exception.BusinessException.require;

import cn.heye.exception.BusinessException.Reason;

public record ShippingRequest(String recipient, String phone, String address) {
    public void validate() {
        require(
                recipient != null
                        && !recipient.isBlank()
                        && recipient.length() <= 30
                        && phone != null
                        && phone.matches("1[3-9][0-9]{9}")
                        && address != null
                        && address.strip().length() >= 5
                        && address.length() <= 160,
                Reason.SHIPPING,
                "请填写收件人、11 位手机号和至少 5 个字的地址。");
    }
}
