package cn.heye;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static cn.heye.Problem.*;

interface Lines extends JpaRepository<OrderLine,Long> {}

interface Reviews extends JpaRepository<Review,Long> {
    boolean existsByLineId(Long lineId);
    @Query("select r.line.id from Review r where r.line.purchase.buyer.id=?1")
    Set<Long> reviewedBy(Long id);
    List<Review> findByLinePurchaseBuyerIdOrderByIdDesc(Long buyer);
    List<Review> findByLinePurchaseSellerIdAndHiddenFalseOrderByIdDesc(Long seller);
    List<Review> findByLineProductIdAndHiddenFalseOrderByIdDesc(Long product);
    List<Review> findAllByOrderByIdDesc();
}

@Service
public class ReviewService {
    private final Reviews reviews;
    private final Lines lines;
    private final ApplicationEventPublisher publisher;
    ReviewService(Reviews reviews, Lines lines, ApplicationEventPublisher publisher) {
        this.reviews=reviews;
        this.lines=lines;
        this.publisher=publisher;
    }

    public record Summary(List<Review> items, BigDecimal average) {}
    Summary product(long id) {
        var list=reviews.findByLineProductIdAndHiddenFalseOrderByIdDesc(id);
        var sum=BigDecimal.valueOf(list.stream().mapToInt(Review::getRating).sum());
        return new Summary(list,list.isEmpty()?null:sum.divide(BigDecimal.valueOf(list.size()),1,RoundingMode.HALF_UP));
    }

    Set<Long> reviewed(Account me) { return reviews.reviewedBy(me.id); }
    List<Review> mine(Account me) { return reviews.findByLinePurchaseBuyerIdOrderByIdDesc(me.id); }
    List<Review> received(Account me) {
        if (me.isAdmin()) return reviews.findAllByOrderByIdDesc();
        if (!me.isFarmer()) throw forbidden();
        return reviews.findByLinePurchaseSellerIdAndHiddenFalseOrderByIdDesc(me.id);
    }

    OrderLine eligible(Account me, long lineId) {
        OrderLine line=lines.findById(lineId).orElseThrow(Problem::missing);
        if (!me.id.equals(line.purchase.buyer.id)) throw forbidden();
        require(!me.id.equals(line.purchase.seller.id) && !me.id.equals(line.product.owner.id),
            "/orders","不能评价自己店铺的商品。");
        require(line.purchase.state==Purchase.State.DONE,"/orders","请先确认收货。");
        require(!reviews.existsByLineId(lineId),"/reviews","这件商品已评价。");
        return line;
    }

    @Transactional
    public void submit(Account me, long lineId, int rating, String content) {
        OrderLine line=eligible(me,lineId);
        require(rating>=1 && rating<=5 && content!=null && !content.isBlank() && content.length()<=500,
            "/reviews/new?line="+lineId,"请选择 1 至 5 星，并填写不超过 500 字的评价。");
        Review r=new Review();
        r.line=line;
        r.rating=rating;
        r.content=content.strip();
        r.createdAt=Inbox.now();
        reviews.save(r);
        publisher.publishEvent(new Inbox.Event(line.purchase.seller.id,"REVIEW:"+r.id,"收到新评价",
            line.product.name+" · "+rating+" 星","/farmer/reviews#review-"+r.id));
    }

    @Transactional
    public void moderate(Account me, long id, boolean hidden) {
        if (!me.isAdmin()) throw forbidden();
        reviews.findById(id).orElseThrow(Problem::missing).hidden=hidden;
    }
}
