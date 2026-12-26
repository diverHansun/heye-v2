package cn.heye.repository;

import cn.heye.model.Review;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Set;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    boolean existsByLineId(Long lineId);

    @Query("select r.line.id from Review r where r.line.purchase.buyer.id=?1")
    Set<Long> reviewedBy(Long id);

    List<Review> findByLinePurchaseBuyerIdOrderByIdDesc(Long buyer);

    List<Review> findByLinePurchaseSellerIdAndHiddenFalseOrderByIdDesc(Long seller);

    List<Review> findByLineProductIdAndHiddenFalseOrderByIdDesc(Long product);

    List<Review> findAllByOrderByIdDesc();
}
