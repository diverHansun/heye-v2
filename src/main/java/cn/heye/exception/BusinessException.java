package cn.heye.exception;

public class BusinessException extends RuntimeException {
    public enum Reason {
        NOT_FOUND,
        FORBIDDEN,
        REGISTRATION,
        FARM_PROFILE,
        TRACE,
        PRODUCT,
        CART,
        SHIPPING,
        ORDER,
        SHIPMENT,
        ALREADY_REVIEWED,
        REVIEW_CONTENT
    }

    private final Reason reason;
    private final Long subjectId;

    public BusinessException(Reason reason, String message) {
        this(reason, message, null);
    }

    public BusinessException(Reason reason, String message, Long subjectId) {
        super(message);
        this.subjectId = subjectId;
        this.reason = reason;
    }

    public Long subjectId() {
        return subjectId;
    }

    public Reason reason() {
        return reason;
    }

    public static BusinessException missing() {
        return new BusinessException(Reason.NOT_FOUND, "未找到记录");
    }

    public static BusinessException forbidden() {
        return new BusinessException(Reason.FORBIDDEN, "无权访问");
    }

    public static void require(boolean condition, Reason reason, String message) {
        if (!condition) throw new BusinessException(reason, message);
    }
}
