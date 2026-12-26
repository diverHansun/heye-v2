package cn.heye.repository;

import cn.heye.model.TraceEvent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TraceEventRepository extends JpaRepository<TraceEvent, Long> {
    List<TraceEvent> findByProductIdOrderByEventDateAscIdAsc(Long id);
}
