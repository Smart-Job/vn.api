package org.backend.home.service;

/**
 * Overrides of the AI rerank for one caller (the chatbot's match tool); null fields keep the
 * {@code app.home.ai} values used by the home page.
 *
 * @param model               model the wrapper should use; blank = its default
 * @param poolSize            rule-ranked posts sent to the model
 * @param descriptionMaxChars post descriptions are cut to this length
 */
public record AiRankOptions(String model, Integer poolSize, Integer descriptionMaxChars) {
}
