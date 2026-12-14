package com.ferreteriavm.api.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductUnitRepository extends JpaRepository<ProductUnit, Long> {
    List<ProductUnit> findByProductIdOrderByIdAsc(Long productId);

    List<ProductUnit> findByProductIdInOrderByIdAsc(Collection<Long> productIds);

    boolean existsByProductIdAndUnitId(Long productId, Long unitId);

    boolean existsByProductIdAndUnitIdAndIdNot(Long productId, Long unitId, Long id);

    Optional<ProductUnit> findByIdAndProductId(Long id, Long productId);

    @Modifying
    @Query("UPDATE ProductUnit pu SET pu.allowsFraction = false WHERE pu.unit.id = :unitId")
    void disableFractionByUnitId(@Param("unitId") Long unitId);
}
