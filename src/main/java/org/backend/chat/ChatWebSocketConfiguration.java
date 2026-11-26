package org.backend.chat;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
@EnableConfigurationProperties(ChatProperties.class)
@ConditionalOnProperty(prefix="app.chat",name="enabled",havingValue="true",matchIfMissing=true)
public class ChatWebSocketConfiguration implements WebSocketConfigurer {
    private final ChatRealtime handler;
    private final ChatProperties properties;

    public ChatWebSocketConfiguration(
            ChatRealtime handler,
            ChatProperties properties) {
        this.handler = handler;
        this.properties = properties;
    }
    @Override public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler,"/ws/chat").setAllowedOriginPatterns(properties.getAllowedOrigins().toArray(String[]::new));
    }
    /** Only the upgrade is public; the handler sends no user data until its AUTH frame is validated. */
    @Bean @Order(1)
    SecurityFilterChain recruitmentChatSocketSecurity(HttpSecurity http) throws Exception {
        return http.securityMatcher("/ws/chat").csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a->a.anyRequest().permitAll()).build();
    }
}
