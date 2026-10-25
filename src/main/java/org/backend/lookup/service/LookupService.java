package org.backend.lookup.service;

import org.backend.lookup.dto.response.LookupValueResponse;

import java.util.List;

public interface LookupService {

    List<LookupValueResponse> getActiveValues(String type);
    List<LookupValueResponse> resolveReferences(String type, List<String> codes);
}
