package com.sakshi.flashsale.sale;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface FlashSaleRepository extends JpaRepository<FlashSaleEntity, Long> {

    @EntityGraph(attributePaths = "product")
    List<FlashSaleEntity> findByStartTimeBeforeAndEndTimeAfter(Instant startBefore, Instant endAfter);
}