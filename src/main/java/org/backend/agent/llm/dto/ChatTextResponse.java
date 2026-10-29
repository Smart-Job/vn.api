package org.backend.agent.llm.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/** response_code = 0 là thành công, câu trả lời nằm ở data. */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record ChatTextResponse(Integer responseCode, String keyMessage, String message, String data) {

    public static final int SUCCESS = 0;

    public boolean isSuccess() {
        return responseCode != null && responseCode == SUCCESS;
    }
}
