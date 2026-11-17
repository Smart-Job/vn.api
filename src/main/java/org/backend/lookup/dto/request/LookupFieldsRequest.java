package org.backend.lookup.dto.request;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class LookupFieldsRequest {
    @NotBlank(message = "LOOKUP_VALID_NAME_REQUIRED") @Size(max = 100) private String name;
    @Size(max = 100) private String nameEn;
    @Size(max = 255) private String description;
    @Size(max = 255) private String descriptionEn;
    @NotNull @Min(0) @Max(1000000) private Integer displayOrder;
}
