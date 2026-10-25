package org.backend.lookup.dto.request;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class CreateLookupRequest extends LookupFieldsRequest {
    @NotBlank @Size(max = 50) private String type;
    @NotBlank @Pattern(regexp = "[A-Za-z][A-Za-z0-9_]{0,49}") private String code;
}
