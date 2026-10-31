package org.backend.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.support.realtime.SupportChangePublisher;
import org.backend.support.realtime.SupportRealtimeRedisFanout;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class SupportRealtimeRedisFanoutTest {
    @Test void anotherInstanceReceivesTheCommittedChangeAndTheOriginIgnoresItsOwnRedisEcho() {
        var senderRedis=mock(StringRedisTemplate.class);
        var senderEvents=mock(ApplicationEventPublisher.class);
        var receiverEvents=mock(ApplicationEventPublisher.class);
        var json=new ObjectMapper();
        var sender=new SupportRealtimeRedisFanout(senderRedis,json,senderEvents,"smartjob:support:test");
        var receiver=new SupportRealtimeRedisFanout(mock(StringRedisTemplate.class),json,receiverEvents,"smartjob:support:test");
        var change=new SupportChangePublisher.CommittedChange(UUID.randomUUID(),
                SupportChangePublisher.Type.CONVERSATION_CHANGED,42,7,null,null,3,4,2,10L,true,true);

        sender.publishLocalChange(change);

        var payload=ArgumentCaptor.forClass(String.class);
        verify(senderRedis).convertAndSend(eq("smartjob:support:test"),payload.capture());
        var channel="smartjob:support:test".getBytes(StandardCharsets.UTF_8);
        var body=payload.getValue().getBytes(StandardCharsets.UTF_8);
        var redisMessage=new DefaultMessage(channel,body);

        receiver.onMessage(redisMessage,null);
        var relayed=ArgumentCaptor.forClass(SupportRealtimeRedisFanout.RelayedChange.class);
        verify(receiverEvents).publishEvent(relayed.capture());
        assertEquals(change,relayed.getValue().change());

        sender.onMessage(redisMessage,null);
        verifyNoInteractions(senderEvents);
    }
}
