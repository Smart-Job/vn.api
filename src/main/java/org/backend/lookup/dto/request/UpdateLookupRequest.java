package org.backend.lookup.dto.request;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class UpdateLookupRequest extends LookupFieldsRequest {
    @NotNull @PositiveOrZero private Long expectedVersion;
}
