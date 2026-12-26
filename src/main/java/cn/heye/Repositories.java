package cn.heye;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface Accounts extends JpaRepository<Account, Long> {
    Optional<Account> findByUsername(String username);
    List<Account> findByRoleOrderById(String role);
    List<Account> findByRoleAndEnabledTrueOrderById(String role);
}

interface Products extends JpaRepository<Product, Long> {
    @EntityGraph(attributePaths = "owner")
    List<Product> findAllByOrderById();
    Optional<Product> findByCode(String code);
    List<Product> findByOwnerIdOrderByIdDesc(Long ownerId);

    // 批量更新不触发 JPA 的 @Version，需要同步推进版本，让旧的库存编辑页失效。
    @Modifying
    @Query("""
        update Product p set p.stock = p.stock - ?2, p.version = p.version + 1
        where p.id = ?1 and p.stock >= ?2 and p.active = true and p.priceCents = ?3
        and p.owner.id <> ?4 and p.owner.id in (select a.id from Account a where a.enabled = true)
        """)
    int reserve(Long id, int count, int price, Long buyerId);
}

interface Events extends JpaRepository<TraceEvent, Long> {
    List<TraceEvent> findByProductIdOrderByEventDateAscIdAsc(Long id);
}

interface Favorites extends JpaRepository<Favorite, Long> {
    Optional<Favorite> findByBuyerIdAndProductId(Long buyer, Long product);
    List<Favorite> findByBuyerIdOrderByIdDesc(Long buyer);
}

interface Purchases extends JpaRepository<Purchase, Long> {
    List<Purchase> findByStateAndPaymentDueAtLessThanEqual(Purchase.State state, long deadline);
    @EntityGraph(attributePaths = {"lines.product", "seller", "buyer"})
    List<Purchase> findByBuyerIdOrderByIdDesc(Long buyer);
    @EntityGraph(attributePaths = {"lines.product", "seller", "buyer"})
    List<Purchase> findBySellerIdOrderByIdDesc(Long seller);
    @EntityGraph(attributePaths = {"lines.product", "seller", "buyer"})
    List<Purchase> findAllByOrderByIdDesc();
}
