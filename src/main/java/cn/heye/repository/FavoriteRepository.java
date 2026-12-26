package cn.heye.repository;

import cn.heye.model.Favorite;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FavoriteRepository extends JpaRepository<Favorite, Long> {
    Optional<Favorite> findByBuyerIdAndProductId(Long buyer, Long product);

    List<Favorite> findByBuyerIdOrderByIdDesc(Long buyer);
}
