package com.sakshi.flashsale.order;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PurchaseAttemptRepository extends JpaRepository<PurchaseAttemptEntity, Long> {

    List<PurchaseAttemptEntity> findByFlashSaleId(Long flashSaleId);
}