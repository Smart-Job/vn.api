package org.backend.lookup.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.lookup.service.LookupService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class LookupServiceImpl implements LookupService {

    private final LookupValueRepository lookupValueRepository;

    @Override
    @Transactional(readOnly = true)
    public List<LookupValueResponse> getActiveValues(String type) {
        return lookupValueRepository.findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc(normalizeType(type))
                .stream()
                .map(LookupValueResponse::from)
                .toList();
    }

    private String normalizeType(String type) {
        return type.trim().toUpperCase(Locale.ROOT);
    }
}
