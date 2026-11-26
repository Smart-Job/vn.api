package org.backend.company.service;

import org.backend.address.entity.Address;
import org.backend.company.entity.Company;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Values, not mutable entity/collection references: keeps the true before state. */
public final class AdminCompanyAuditSnapshot {
    private AdminCompanyAuditSnapshot() { }
    public static Map<String, Object> of(Company company, long version) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("version", version);
        snapshot.put("verificationStatus", company.getVerificationStatus());
        snapshot.put("companyType", company.getCompanyType());
        snapshot.put("name", company.getName());
        snapshot.put("taxCode", company.getTaxCode());
        snapshot.put("tradeName", company.getTradeName());
        snapshot.put("tradeNameSameAsRegisteredName", company.isTradeNameSameAsRegisteredName());
        snapshot.put("website", company.getWebsite());
        snapshot.put("noWebsite", company.isNoWebsite());
        snapshot.put("activityFieldCodes", copy(company.getActivityFieldCodes()));
        snapshot.put("mainActivityCode", company.getMainActivityCode());
        snapshot.put("market", company.getMarket());
        snapshot.put("targetCustomers", company.getTargetCustomers());
        snapshot.put("phone", company.getPhone());
        snapshot.put("description", company.getDescription());
        snapshot.put("employeeBenefits", company.getEmployeeBenefits());
        snapshot.put("logoFileId", company.getLogoFileId());
        snapshot.put("logoUrl", company.getLogoUrl());
        snapshot.put("noLogo", company.isNoLogo());
        snapshot.put("imageFileIds", copy(company.getImageFileIds()));
        snapshot.put("imageUrls", copy(company.getImageUrls()));
        snapshot.put("address", addressSnapshot(company.getAddress()));
        return snapshot;
    }

    private static Map<String, Object> addressSnapshot(Address address) {
        if (address == null) {
            return null;
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", address.getId());
        snapshot.put("detailAddress", address.getDetailAddress());
        snapshot.put("provinceCode", address.getProvince() == null ? null : address.getProvince().getCode());
        snapshot.put("wardCode", address.getWard() == null ? null : address.getWard().getCode());
        snapshot.put("longitude", address.getLongitude());
        snapshot.put("latitude", address.getLatitude());
        return snapshot;
    }

    private static <T> List<T> copy(List<T> values) {
        return values == null ? List.of() : new ArrayList<>(values);
    }
}
