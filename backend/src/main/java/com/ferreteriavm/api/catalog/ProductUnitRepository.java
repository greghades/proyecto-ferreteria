package com.ferreteriavm.api.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductUnitRepository extends JpaRepository<ProductUnit, Long> {
    List<ProductUnit> findByProductIdOrderByIdAsc(Long productId);

    List<ProductUnit> findByProductIdInOrderByIdAsc(Collection<Long> productIds);

    boolean existsByProductIdAndUnitId(Long productId, Long unitId);

    boolean existsByProductIdAndUnitIdAndIdNot(Long productId, Long unitId, Long id);

    Optional<ProductUnit> findByIdAndProductId(Long id, Long productId);
}
