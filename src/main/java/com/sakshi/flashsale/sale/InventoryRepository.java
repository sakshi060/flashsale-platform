package com.sakshi.flashsale.sale;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface InventoryRepository extends JpaRepository<InventoryEntity, Long> {

    @EntityGraph(attributePaths = {"flashSale", "flashSale.product"})
    Optional<InventoryEntity> findByFlashSaleId(Long flashSaleId);

    List<InventoryEntity> findByFlashSaleIdIn(Collection<Long> flashSaleIds);

    // Inventory of sales that are live right now, with the sale loaded in the same query
    @Query("select i from InventoryEntity i join fetch i.flashSale s where s.startTime <= :now and s.endTime > :now")
    List<InventoryEntity> findLive(@Param("now") Instant now);

    // Atomic check-and-decrement; returns 1 if stock was taken, 0 if not enough was left
    @Modifying
    @Query(value = "UPDATE inventory SET available_quantity = available_quantity - :quantity "
            + "WHERE flash_sale_id = :flashSaleId AND available_quantity >= :quantity",
            nativeQuery = true)
    int decrementStock(@Param("flashSaleId") Long flashSaleId, @Param("quantity") int quantity);
}