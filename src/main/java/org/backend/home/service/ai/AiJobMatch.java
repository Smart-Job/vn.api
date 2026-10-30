package org.backend.home.service.ai;

import java.io.Serializable;
import java.util.List;

/** The model's verdict on one post. Serializable because rankings are cached in Redis with JDK serialization. */
public record AiJobMatch(Long postId, int score, String reason, List<String> matchedSkills,
                         List<String> missingSkills) implements Serializable {

    /** One model call's verdicts, as cached. */
    public record Ranking(List<AiJobMatch> matches) implements Serializable {
    }
}
