package cn.heye.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ProductCreateRequest(
        String name,
        String category,
        String picture,
        String origin,
        String spec,
        String description,
        BigDecimal price,
        int stock,
        String firstRecord,
        LocalDate date,
        String firstStage) {}
