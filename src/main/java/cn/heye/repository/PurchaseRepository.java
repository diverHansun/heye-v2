package cn.heye.repository;

import cn.heye.model.Purchase;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PurchaseRepository extends JpaRepository<Purchase, Long> {
    List<Purchase> findByStateAndPaymentDueAtLessThanEqual(Purchase.State state, long deadline);

    @EntityGraph(attributePaths = {"lines.product", "seller", "buyer"})
    List<Purchase> findByBuyerIdOrderByIdDesc(Long buyer);

    @EntityGraph(attributePaths = {"lines.product", "seller", "buyer"})
    List<Purchase> findBySellerIdOrderByIdDesc(Long seller);

    @EntityGraph(attributePaths = {"lines.product", "seller", "buyer"})
    List<Purchase> findAllByOrderByIdDesc();
}
