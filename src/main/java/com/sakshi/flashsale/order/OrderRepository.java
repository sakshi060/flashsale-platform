package com.sakshi.flashsale.order;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OrderRepository extends JpaRepository<OrderEntity, Long> {

    // Load the sale and its product in the same query, so the DTO needs no lazy loading
    @EntityGraph(attributePaths = {"flashSale", "flashSale.product"})
    Optional<OrderEntity> findWithSaleById(Long id);

    // Used to detect a retry: same user, same key
    @EntityGraph(attributePaths = {"flashSale", "flashSale.product"})
    Optional<OrderEntity> findWithSaleByUserIdAndIdempotencyKey(Long userId, String idempotencyKey);

    // How many units this user has already bought in this sale (0 if none)
    @Query("select coalesce(sum(o.quantity), 0L) from OrderEntity o "
            + "where o.flashSale.id = :flashSaleId and o.userId = :userId")
    long sumQuantityByFlashSaleIdAndUserId(@Param("flashSaleId") Long flashSaleId,
                                           @Param("userId") Long userId);

    long countByFlashSaleId(Long flashSaleId);
}