package com.sakshi.flashsale.sale;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface InventoryRepository extends JpaRepository<InventoryEntity, Long> {

    @EntityGraph(attributePaths = {"flashSale", "flashSale.product"})
    Optional<InventoryEntity> findByFlashSaleId(Long flashSaleId);

    List<InventoryEntity> findByFlashSaleIdIn(Collection<Long> flashSaleIds);
}