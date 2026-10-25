package org.backend.company.service;

import org.backend.company.entity.Company;
import java.util.*;

/** Values, not mutable entity/collection references: keeps the true before state. */
public final class AdminCompanyAuditSnapshot {
    private AdminCompanyAuditSnapshot() { }
    public static Map<String,Object> of(Company c,long version) {
        var s = new LinkedHashMap<String,Object>();
        s.put("version",version);s.put("verificationStatus",c.getVerificationStatus());
        s.put("companyType",c.getCompanyType());s.put("name",c.getName());s.put("taxCode",c.getTaxCode());
        s.put("tradeName",c.getTradeName());s.put("tradeNameSameAsRegisteredName",c.isTradeNameSameAsRegisteredName());
        s.put("website",c.getWebsite());s.put("noWebsite",c.isNoWebsite());
        s.put("activityFieldCodes",copy(c.getActivityFieldCodes()));s.put("mainActivityCode",c.getMainActivityCode());
        s.put("market",c.getMarket());s.put("targetCustomers",c.getTargetCustomers());s.put("phone",c.getPhone());
        s.put("description",c.getDescription());s.put("employeeBenefits",c.getEmployeeBenefits());
        s.put("logoFileId",c.getLogoFileId());s.put("logoUrl",c.getLogoUrl());s.put("noLogo",c.isNoLogo());
        s.put("imageFileIds",copy(c.getImageFileIds()));s.put("imageUrls",copy(c.getImageUrls()));
        var a=c.getAddress();
        if(a==null)s.put("address",null);
        else {
            var address=new LinkedHashMap<String,Object>();
            address.put("id",a.getId());address.put("detailAddress",a.getDetailAddress());
            address.put("provinceCode",a.getProvince()==null?null:a.getProvince().getCode());
            address.put("wardCode",a.getWard()==null?null:a.getWard().getCode());
            address.put("longitude",a.getLongitude());address.put("latitude",a.getLatitude());s.put("address",address);
        }
        return s;
    }
    private static <T> List<T> copy(List<T> values){return values==null?List.of():new ArrayList<>(values);}
}
