package org.backend.application.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ApplicationNoteRequest {

    @NotBlank(message = "APPLICATION_VALID_NOTE_REQUIRED")
    @Size(max = 2000, message = "APPLICATION_VALID_NOTE_MAX_2000")
    private String content;
}
