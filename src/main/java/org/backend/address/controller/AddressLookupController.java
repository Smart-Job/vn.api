package org.backend.address.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.backend.address.dto.response.ProvinceResponse;
import org.backend.address.dto.response.WardResponse;
import org.backend.address.service.AddressLookupService;
import org.backend.common.response.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/addresses")
@Tag(name = "[Address] Lookup APIs", description = "Vietnam administrative address lookup values")
public class AddressLookupController {

    private final AddressLookupService addressLookupService;

    @Operation(summary = "Get provinces", description = "Get all provinces and cities")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Provinces retrieved successfully")
    })
    @GetMapping("/provinces")
    public ResponseEntity<ApiResponse<List<ProvinceResponse>>> getProvinces() {
        List<ProvinceResponse> provinces = addressLookupService.getProvinces();
        return ResponseEntity.ok(ApiResponse.success(provinces, "ADDRESS_PROVINCE_LIST_SUCCESS"));
    }

    @Operation(summary = "Get wards by province", description = "Get all wards that belong to a province or city")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Wards retrieved successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Province is invalid")
    })
    @GetMapping("/provinces/{provinceCode}/wards")
    public ResponseEntity<ApiResponse<List<WardResponse>>> getWardsByProvince(@PathVariable Long provinceCode) {
        List<WardResponse> wards = addressLookupService.getWardsByProvince(provinceCode);
        return ResponseEntity.ok(ApiResponse.success(wards, "ADDRESS_WARD_LIST_SUCCESS"));
    }
}
