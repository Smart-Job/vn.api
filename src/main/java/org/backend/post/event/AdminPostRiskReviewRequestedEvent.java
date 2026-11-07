package org.backend.post.event;

public record AdminPostRiskReviewRequestedEvent(Long postId, String requestId) {}
