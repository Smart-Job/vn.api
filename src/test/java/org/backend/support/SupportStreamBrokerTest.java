package org.backend.support;

import org.backend.support.model.SupportModels.Account;
import org.backend.support.model.SupportTypes.Mode;
import org.backend.support.realtime.*;
import org.backend.support.security.SupportAccessPolicy;
import org.backend.user.enums.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.io.IOException;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SupportStreamBrokerTest {
    static SupportAccessPolicy policy() {
        var policy=mock(SupportAccessPolicy.class);
        when(policy.actor(Mode.REQUESTER,null)).thenReturn(new Account(1,"Fixture",UserRole.EMPLOYER,true,true,false,Set.of()));
        return policy;
    }
    static SupportStreamAuthorization auth(Instant expiry) {
        var auth=mock(SupportStreamAuthorization.class);
        when(auth.bearer(anyString())).thenReturn("fixture");when(auth.expiresAt("fixture",1,Mode.REQUESTER)).thenReturn(expiry);
        when(auth.current(anyString(),eq(1L),eq(Mode.REQUESTER))).thenReturn(true);return auth;
    }
    static SupportChangePublisher.CommittedChange change() {
        return new SupportChangePublisher.CommittedChange(UUID.randomUUID(),SupportChangePublisher.Type.CONVERSATION_CHANGED,42,1,null,null,1,2,2);
    }
    @Test void slowClientOverflowClosesOnlyItsStreamInsteadOfBlockingThePublisher() throws Exception {
        var settings=new SupportRealtimeProperties();settings.setMaxPendingPerConnection(1);settings.setSenderThreads(1);settings.setSenderQueueCapacity(1);
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var writes=new AtomicInteger();
        var emitter=new SseEmitter(30_000L) {
            @Override public void send(SseEventBuilder event) throws IOException {
                writes.incrementAndGet();entered.countDown();
                try { if(!release.await(5,TimeUnit.SECONDS)) throw new IOException("fixture slow client"); }
                catch(InterruptedException interrupted) { Thread.currentThread().interrupt();throw new IOException("fixture stopped"); }
            }
        };
        var broker=new SupportStreamBroker(policy(),auth(Instant.now().plusSeconds(30)),settings) {
            @Override protected SseEmitter createEmitter(long timeout) { return emitter; }
        };
        try {
            broker.open(Mode.REQUESTER,"Bearer fixture",null);assertTrue(entered.await(2,TimeUnit.SECONDS));
            long start=System.nanoTime();broker.changed(change());broker.changed(change());
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)<1_000);
            assertEquals(0,broker.connectionCount());assertEquals(1,writes.get());
        } finally { release.countDown();broker.stop(); }
    }
    @Test void expirationWhileAuthorizationLookupIsWaitingCannotSendALateFrame() throws Exception {
        var auth=auth(Instant.now().plusSeconds(2));var block=new AtomicBoolean();var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
        when(auth.current(anyString(),eq(1L),eq(Mode.REQUESTER))).thenAnswer(invocation->{
            if(block.get()) { entered.countDown();release.await(5,TimeUnit.SECONDS); } return true;
        });
        var writes=new AtomicInteger();var ready=new CountDownLatch(1);
        var emitter=new SseEmitter(3_000L) { @Override public void send(SseEventBuilder event) { writes.incrementAndGet();ready.countDown(); } };
        var broker=new SupportStreamBroker(policy(),auth,new SupportRealtimeProperties()) { @Override protected SseEmitter createEmitter(long timeout) { return emitter; } };
        try {
            broker.open(Mode.REQUESTER,"Bearer fixture",null);assertTrue(ready.await(1,TimeUnit.SECONDS));block.set(true);broker.changed(change());
            assertTrue(entered.await(1,TimeUnit.SECONDS));long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(4);
            while(broker.connectionCount()!=0&&System.nanoTime()<deadline) Thread.sleep(20);
            assertEquals(0,broker.connectionCount());release.countDown();
            broker.stop();assertEquals(1,writes.get(),"Only the initial ready frame is allowed");
        } finally { release.countDown();broker.stop(); }
    }
}
