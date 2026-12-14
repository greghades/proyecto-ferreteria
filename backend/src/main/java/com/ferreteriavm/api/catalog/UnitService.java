package com.ferreteriavm.api.catalog;

import com.ferreteriavm.api.catalog.dto.UnitRequest;
import com.ferreteriavm.api.catalog.dto.UnitResponse;
import com.ferreteriavm.api.common.DuplicateResourceException;
import com.ferreteriavm.api.common.ResourceNotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UnitService {

    private final UnitRepository unitRepository;
    private final ProductUnitRepository productUnitRepository;

    public UnitService(UnitRepository unitRepository, ProductUnitRepository productUnitRepository) {
        this.unitRepository = unitRepository;
        this.productUnitRepository = productUnitRepository;
    }

    @Transactional(readOnly = true)
    public List<UnitResponse> listAll() {
        return unitRepository.findAllByOrderByNameAsc().stream()
                .map(UnitResponse::from)
                .toList();
    }

    @Transactional
    public UnitResponse create(UnitRequest request) {
        String trimmedName = request.name().trim();
        if (unitRepository.findByNameIgnoreCase(trimmedName).isPresent()) {
            throw new DuplicateResourceException("Ya existe una unidad con el nombre: " + trimmedName);
        }
        String trimmedAbbr = request.abbreviation().trim();
        boolean allowsFraction = Boolean.TRUE.equals(request.allowsFraction());
        Unit saved = unitRepository.save(new Unit(trimmedName, trimmedAbbr, allowsFraction));
        return UnitResponse.from(saved);
    }

    @Transactional
    public UnitResponse update(Long id, UnitRequest request) {
        Unit unit = unitRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Unidad no encontrada: " + id));
        String trimmedName = request.name().trim();
        if (unitRepository.existsByNameIgnoreCaseAndIdNot(trimmedName, id)) {
            throw new DuplicateResourceException("Ya existe una unidad con el nombre: " + trimmedName);
        }
        String trimmedAbbr = request.abbreviation().trim();
        boolean allowsFraction =
                request.allowsFraction() != null ? request.allowsFraction() : unit.isAllowsFraction();
        unit.update(trimmedName, trimmedAbbr, allowsFraction);
        Unit saved = unitRepository.save(unit);
        if (!allowsFraction) {
            productUnitRepository.disableFractionByUnitId(saved.getId());
        }
        return UnitResponse.from(saved);
    }
}
