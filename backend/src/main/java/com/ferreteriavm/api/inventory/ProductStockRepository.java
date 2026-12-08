package com.ferreteriavm.api.inventory;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ProductStockRepository extends JpaRepository<ProductStock, Long> {

    Optional<ProductStock> findByProductId(Long productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProductStock> findWithLockByProductId(Long productId);

    List<ProductStock> findByProductIdIn(Collection<Long> productIds);

    @Query("""
            SELECT ps FROM ProductStock ps
            JOIN FETCH ps.product p
            JOIN FETCH p.category
            JOIN FETCH p.baseUnit
            WHERE p.active = true AND ps.quantityBase <= p.minimumStock
            ORDER BY CASE WHEN ps.quantityBase = 0 THEN 0 ELSE 1 END, p.name ASC
            """)
    List<ProductStock> findActiveLowStock();
}
