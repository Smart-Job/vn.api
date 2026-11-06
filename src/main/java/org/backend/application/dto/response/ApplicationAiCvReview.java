package org.backend.application.dto.response;

/** Employer-only assessment of one entry in the submitted CV. */
public record ApplicationAiCvReview(String key, String section, String title, Integer score,
                                    String strengths, String gaps, String suggestion) {
}
