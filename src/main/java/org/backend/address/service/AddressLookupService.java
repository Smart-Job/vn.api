package org.backend.address.service;

import lombok.RequiredArgsConstructor;
import org.backend.address.dto.response.ProvinceResponse;
import org.backend.address.dto.response.WardResponse;
import org.backend.address.repository.ProvinceRepository;
import org.backend.address.repository.WardRepository;
import org.backend.common.cache.CacheConfig;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AddressLookupService {
    private final ProvinceRepository provinceRepository;
    private final WardRepository wardRepository;

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.PROVINCES, key = "'all'")
    public List<ProvinceResponse> getProvinces() {
        return provinceRepository.findAllByOrderByNameAsc().stream().map(ProvinceResponse::from).toList();
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.WARDS, key = "#p0")
    public List<WardResponse> getWardsByProvince(Long provinceCode) {
        if (!provinceRepository.existsById(provinceCode)) {
            throw new BadRequestException(ErrorMessage.ADDRESS_PROVINCE_INVALID);
        }
        return wardRepository.findByProvince_CodeOrderByNameAsc(provinceCode).stream().map(WardResponse::from).toList();
    }
}
