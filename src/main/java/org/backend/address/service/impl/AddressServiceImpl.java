package org.backend.address.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.address.dto.request.AddressRequest;
import org.backend.address.entity.Address;
import org.backend.address.entity.Province;
import org.backend.address.entity.Ward;
import org.backend.address.repository.AddressRepository;
import org.backend.address.repository.ProvinceRepository;
import org.backend.address.repository.WardRepository;
import org.backend.address.service.AddressService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class AddressServiceImpl implements AddressService {
    private final AddressRepository addressRepository;
    private final ProvinceRepository provinceRepository;
    private final WardRepository wardRepository;

    @Override
    public Address save(AddressRequest request, Address existing) {
        Province province = provinceRepository.findByCode(request.getProvinceCode())
                .orElseThrow(() -> new BadRequestException(ErrorMessage.ADDRESS_PROVINCE_INVALID));
        Ward ward = wardRepository.findByCode(request.getWardCode())
                .orElseThrow(() -> new BadRequestException(ErrorMessage.ADDRESS_WARD_INVALID));
        if (ward.getProvince() == null || !Objects.equals(province.getCode(), ward.getProvince().getCode())) {
            throw new BadRequestException(ErrorMessage.ADDRESS_WARD_NOT_IN_PROVINCE);
        }
        Address address = existing == null ? new Address() : existing;
        address.setProvince(province);
        address.setWard(ward);
        address.setDetailAddress(request.getDetailAddress().trim());
        address.setLongitude(request.getLongitude());
        address.setLatitude(request.getLatitude());
        return addressRepository.save(address);
    }

    @Override
    public Address copy(Address source) {
        if (source == null) return null;
        return addressRepository.save(Address.builder()
                .province(source.getProvince())
                .ward(source.getWard())
                .detailAddress(source.getDetailAddress())
                .longitude(source.getLongitude())
                .latitude(source.getLatitude())
                .build());
    }

    @Override
    public String format(Address address) {
        if (address == null) return null;
        return Stream.of(address.getDetailAddress(),
                        address.getWard() == null ? null : address.getWard().getName(),
                        address.getProvince() == null ? null : address.getProvince().getName())
                .filter(Objects::nonNull)
                .collect(Collectors.joining(", "));
    }
}
