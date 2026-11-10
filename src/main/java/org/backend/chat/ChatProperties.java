package org.backend.chat;

import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix="app.chat")
public class ChatProperties {
    private List<String> allowedOrigins=List.of("https://web.phhjob.click","https://employer.phhjob.click",
            "http://localhost:*","http://127.0.0.1:*");
    private int maxConnectionsPerUser=5;
}
