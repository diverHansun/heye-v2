package cn.heye.service;

import static cn.heye.exception.BusinessException.*;

import cn.heye.dto.NotificationEvent;
import cn.heye.exception.BusinessException;
import cn.heye.exception.BusinessException.Reason;
import cn.heye.model.Account;
import cn.heye.model.OrderLine;
import cn.heye.model.Purchase;
import cn.heye.model.Review;
import cn.heye.repository.OrderLineRepository;
import cn.heye.repository.ReviewRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
public class ReviewService {
    private final ReviewRepository reviews;
    private final OrderLineRepository lines;
    private final ApplicationEventPublisher publisher;

    ReviewService(
            ReviewRepository reviews,
            OrderLineRepository lines,
            ApplicationEventPublisher publisher) {
        this.reviews = reviews;
        this.lines = lines;
        this.publisher = publisher;
    }

    public record Summary(List<Review> items, BigDecimal average) {}

    public Summary product(long id) {
        var list = reviews.findByLineProductIdAndHiddenFalseOrderByIdDesc(id);
        var sum = BigDecimal.valueOf(list.stream().mapToInt(Review::getRating).sum());
        return new Summary(
                list,
                list.isEmpty()
                        ? null
                        : sum.divide(BigDecimal.valueOf(list.size()), 1, RoundingMode.HALF_UP));
    }

    public Set<Long> reviewed(Account me) {
        return reviews.reviewedBy(me.getId());
    }

    public List<Review> mine(Account me) {
        return reviews.findByLinePurchaseBuyerIdOrderByIdDesc(me.getId());
    }

    public List<Review> received(Account me) {
        if (me.isAdmin()) return reviews.findAllByOrderByIdDesc();
        if (!me.isFarmer()) throw forbidden();
        return reviews.findByLinePurchaseSellerIdAndHiddenFalseOrderByIdDesc(me.getId());
    }

    public OrderLine eligible(Account me, long lineId) {
        OrderLine line = lines.findById(lineId).orElseThrow(BusinessException::missing);
        if (!me.getId().equals(line.getPurchase().getBuyer().getId())) throw forbidden();
        require(
                !me.getId().equals(line.getPurchase().getSeller().getId())
                        && !me.getId().equals(line.getProduct().getOwner().getId()),
                Reason.ORDER,
                "不能评价自己店铺的商品。");
        require(line.getPurchase().getState() == Purchase.State.DONE, Reason.ORDER, "请先确认收货。");
        require(!reviews.existsByLineId(lineId), Reason.ALREADY_REVIEWED, "这件商品已评价。");
        return line;
    }

    @Transactional
    public void submit(Account me, long lineId, int rating, String content) {
        OrderLine line = eligible(me, lineId);
        if (rating < 1
                || rating > 5
                || content == null
                || content.isBlank()
                || content.length() > 500) {
            throw new BusinessException(
                    Reason.REVIEW_CONTENT, "请选择 1 至 5 星，并填写不超过 500 字的评价。", lineId);
        }
        Review r = new Review(line, rating, content.strip(), NotificationService.now());
        reviews.save(r);
        publisher.publishEvent(
                new NotificationEvent(
                        line.getPurchase().getSeller().getId(),
                        "REVIEW:" + r.getId(),
                        "收到新评价",
                        line.getProduct().getName() + " · " + rating + " 星",
                        "/farmer/reviews#review-" + r.getId()));
    }

    @Transactional
    public void moderate(Account me, long id, boolean hidden) {
        if (!me.isAdmin()) throw forbidden();
        reviews.findById(id).orElseThrow(BusinessException::missing).setHidden(hidden);
    }
}
