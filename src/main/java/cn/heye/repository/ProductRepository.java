package cn.heye.repository;

import cn.heye.model.Product;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {
    @EntityGraph(attributePaths = "owner")
    List<Product> findAllByOrderById();

    Optional<Product> findByCode(String code);

    List<Product> findByOwnerIdOrderByIdDesc(Long ownerId);

    // 批量更新不触发 JPA 的 @Version，需要同步推进版本，让旧的库存编辑页失效。
    @Modifying
    @Query(
            """
            update Product p set p.stock = p.stock - ?2, p.version = p.version + 1
            where p.id = ?1 and p.stock >= ?2 and p.active = true and p.priceCents = ?3
            and p.owner.id <> ?4 and p.owner.id in (select a.id from Account a where a.enabled = true)
            """)
    int reserve(Long id, int count, int price, Long buyerId);
}
