package org.backend.resume.dto.response;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

public record AdminResumeTemplateResponse(@JsonUnwrapped ResumeTemplateResponse template, long version) { }
