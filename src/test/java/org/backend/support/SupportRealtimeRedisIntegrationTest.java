package org.backend.support;

import org.backend.support.realtime.SupportChangePublisher;
import org.backend.support.realtime.SupportRealtimeRedisFanout;
import org.backend.support.realtime.SupportRealtimeRedisConfiguration;
import org.backend.common.security.JwtProperties;
import org.backend.common.security.JwtService;
import org.backend.permission.entity.Permission;
import org.backend.role.entity.Role;
import org.backend.support.repository.SupportRepository;
import org.backend.support.model.SupportModels;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.repository.UserSettingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.liquibase.LiquibaseAutoConfiguration;
import org.springframework.boot.autoconfigure.mail.MailSenderAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.backend.common.config.SecurityConfig;
import org.backend.common.config.WebConfig;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.common.security.CustomAccessDeniedHandler;
import org.backend.common.security.CustomAuthenticationEntryPoint;
import org.backend.common.security.JwtAuthenticationFilter;
import org.backend.support.controller.SupportExceptionAdvice;
import org.backend.support.controller.SupportStreamController;
import org.backend.support.realtime.SupportRealtimeProperties;
import org.backend.support.realtime.SupportStreamAuthorization;
import org.backend.support.realtime.SupportStreamBroker;
import org.backend.support.security.SupportAccessPolicy;
import org.springframework.http.ResponseEntity;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.Optional;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/** Opt-in only: run with a disposable real Redis on loopback and support.test.redis-port set. */
@Timeout(120)
class SupportRealtimeRedisIntegrationTest {
    @Test
    @EnabledIfSystemProperty(named="support.test.redis-port",matches="[0-9]+")
    void twoIndependentRedisClientsRelayAnEventAcrossInstancesAndIgnoreTheOriginEcho() throws Exception {
        int port=Integer.parseInt(System.getProperty("support.test.redis-port"));
        String channel="smartjob:support:it:"+UUID.randomUUID();
        var factoryA=factory(port);var factoryB=factory(port);
        var redisA=new StringRedisTemplate(factoryA);redisA.afterPropertiesSet();
        var redisB=new StringRedisTemplate(factoryB);redisB.afterPropertiesSet();
        var received=new AtomicReference<SupportRealtimeRedisFanout.RelayedChange>();
        var delivered=new CountDownLatch(1);
        ApplicationEventPublisher eventsA=discardEvents();
        ApplicationEventPublisher eventsB=captureRelayed(received,delivered);
        var relayA=new SupportRealtimeRedisFanout(redisA,new com.fasterxml.jackson.databind.ObjectMapper(),eventsA,channel);
        var relayB=new SupportRealtimeRedisFanout(redisB,new com.fasterxml.jackson.databind.ObjectMapper(),eventsB,channel);
        var listenerA=listener(factoryA,relayA,channel);var listenerB=listener(factoryB,relayB,channel);
        try {
            listenerA.afterPropertiesSet();listenerB.afterPropertiesSet();listenerA.start();listenerB.start();
            awaitListening(listenerA);awaitListening(listenerB);
            var change=new SupportChangePublisher.CommittedChange(UUID.randomUUID(),
                    SupportChangePublisher.Type.CONVERSATION_CHANGED,42,7,null,null,3,4,2,10L,true,true);

            relayA.publishLocalChange(change);

            assertTrue(delivered.await(5,TimeUnit.SECONDS),"instance B should receive the event over Redis Pub/Sub");
            assertEquals(change,received.get().change());
        } finally {
            listenerA.stop();listenerB.stop();
            destroy(factoryA);destroy(factoryB);
        }
    }

    @Test
    @EnabledIfSystemProperty(named="support.test.redis-port",matches="[0-9]+")
    void twoIndependentBackendContextsDeliverSseAcrossRealRedis() throws Exception {
        int port=Integer.parseInt(System.getProperty("support.test.redis-port"));
        String channel="smartjob:support:contexts:"+UUID.randomUUID();
        ServletWebServerApplicationContext instanceA=null,instanceB=null;
        HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).version(HttpClient.Version.HTTP_1_1).build();
        EventStream stream=null;
        Object previousResolver=ReflectionTestUtils.getField(ErrorMessageLanguage.class,"instance");
        try {
            instanceA=startInstance(port,channel);instanceB=startInstance(port,channel);
            configureFixture(instanceA);configureFixture(instanceB);
            awaitListening(instanceA.getBean(RedisMessageListenerContainer.class));
            awaitListening(instanceB.getBean(RedisMessageListenerContainer.class));
            User admin=(User)instanceA.getBean(UserRepository.class).findByIdWithRolesAndPermissions(10L).orElseThrow();
            String token=instanceA.getBean(JwtService.class).generateAccessToken(admin);
            String url="http://127.0.0.1:"+instanceB.getWebServer().getPort()+"/api/v1/admin/support/stream";
            var request=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10))
                    .header(HttpHeaders.AUTHORIZATION,"Bearer "+token)
                    .header(HttpHeaders.ACCEPT,MediaType.TEXT_EVENT_STREAM_VALUE).GET().build();
            var response=http.send(request,HttpResponse.BodyHandlers.ofInputStream());
            assertEquals(200,response.statusCode());stream=new EventStream(response.body());
            assertEquals("support.ready",stream.next(3_000).name());

            var change=new SupportChangePublisher.CommittedChange(UUID.randomUUID(),
                    SupportChangePublisher.Type.CONVERSATION_CHANGED,42,7,null,null,3,4,2,null,false,true);
            instanceA.publishEvent(change);

            var relayed=stream.next(5_000);
            assertEquals("support.changed",relayed.name());
            assertTrue(relayed.data().contains("\"conversationId\":\"42\""));
        } finally {
            if(stream!=null) stream.close();
            if(instanceB!=null) instanceB.close();
            if(instanceA!=null) instanceA.close();
            http.shutdownNow();
            ReflectionTestUtils.setField(ErrorMessageLanguage.class,"instance",previousResolver);
        }
    }

    private static ServletWebServerApplicationContext startInstance(int redisPort,String channel) {
        var application=new SpringApplication(RedisBackendInstance.class);application.setBannerMode(Banner.Mode.OFF);application.setLogStartupInfo(false);
        return (ServletWebServerApplicationContext)application.run("--spring.config.name=support-isolated-redis-test",
                "--server.address=127.0.0.1","--server.port=0","--server.shutdown=immediate",
                "--support.enabled=true","--support.realtime.enabled=true","--support.realtime.redis-fanout-enabled=true",
                "--support.realtime.redis-channel="+channel,"--support.realtime.max-connection-millis=30000",
                "--support.test.redis-port="+redisPort,"--spring.main.allow-bean-definition-overriding=false");
    }

    private static void configureFixture(ServletWebServerApplicationContext context) {
        var permissions=Set.of(Permission.builder().name("support_read").build(),Permission.builder().name("support_reply").build());
        var user=User.builder().id(10L).email("fixture10@example.invalid").fullName("Fixture Admin")
                .role(UserRole.ADMIN).active(true).emailVerified(true)
                .roles(Set.of(Role.builder().name("ADMIN").permissions(permissions).build())).build();
        var users=context.getBean(UserRepository.class);var accounts=context.getBean(SupportRepository.class);
        when(users.findByIdWithRolesAndPermissions(anyLong())).thenAnswer(call->call.getArgument(0).equals(10L)?Optional.of(user):Optional.empty());
        when(accounts.account(anyLong())).thenAnswer(call->call.getArgument(0).equals(10L)
                ?new SupportModels.Account(10L,"Fixture Admin",UserRole.ADMIN,true,true,false,Set.of("support_read","support_reply")):null);
    }

    @TestConfiguration
    @EnableAutoConfiguration(exclude={DataSourceAutoConfiguration.class,HibernateJpaAutoConfiguration.class,
            JpaRepositoriesAutoConfiguration.class,LiquibaseAutoConfiguration.class,RedisAutoConfiguration.class,
            RedisRepositoriesAutoConfiguration.class,MailSenderAutoConfiguration.class,UserDetailsServiceAutoConfiguration.class})
    @Import({SecurityConfig.class,WebConfig.class,ErrorMessageLanguage.class,JwtAuthenticationFilter.class,
            CustomAuthenticationEntryPoint.class,CustomAccessDeniedHandler.class,SupportAccessPolicy.class,
            SupportRealtimeProperties.class,SupportStreamAuthorization.class,SupportStreamBroker.class,
            SupportRealtimeRedisConfiguration.class,SupportStreamController.class,SupportExceptionAdvice.class})
    static class RedisBackendInstance {
        @Bean UserRepository users() { return org.mockito.Mockito.mock(UserRepository.class); }
        @Bean UserSettingRepository userSettings() { return org.mockito.Mockito.mock(UserSettingRepository.class); }
        @Bean SupportRepository supportRepository() { return org.mockito.Mockito.mock(SupportRepository.class); }
        @Bean JwtProperties jwtProperties() {
            var properties=new JwtProperties();properties.setSecret("support-stream-fixture-signing-key-only-0123456789-abcdefghijklmnopqrstuvwxyz");
            properties.setAccessTokenExpirationMs(60_000);properties.setRefreshTokenExpirationMs(120_000);return properties;
        }
        @Bean JwtService jwt(JwtProperties properties) { return new JwtService(properties); }
        @Bean RedisConnectionFactory supportTestRedisConnectionFactory(org.springframework.core.env.Environment env) {
            return new LettuceConnectionFactory("127.0.0.1",env.getRequiredProperty("support.test.redis-port",Integer.class));
        }
        @Bean StringRedisTemplate supportTestRedisTemplate(RedisConnectionFactory factory) { return new StringRedisTemplate(factory); }
    }

    private record Frame(String name,String data) { }
    private static final class EventStream implements AutoCloseable {
        private final InputStream input;
        private final BlockingQueue<Frame> frames=new LinkedBlockingQueue<>();
        private final ExecutorService reader=Executors.newSingleThreadExecutor();
        EventStream(InputStream input) {
            this.input=input;
            reader.submit(()->{
                try(var lines=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))) {
                    String name=null;StringBuilder data=new StringBuilder();String line;
                    while((line=lines.readLine())!=null) {
                        if(line.startsWith("event:")) name=line.substring(6).strip();
                        else if(line.startsWith("data:")) data.append(line.substring(5).strip());
                        else if(line.isEmpty()) { if(name!=null&&!data.isEmpty()) frames.offer(new Frame(name,data.toString()));name=null;data.setLength(0); }
                    }
                } catch(IOException ignored) { }
            });
        }
        Frame next(long millis) throws Exception {
            Frame frame=frames.poll(millis,TimeUnit.MILLISECONDS);assertNotNull(frame,"Expected relayed SSE frame");return frame;
        }
        @Override public void close() { try{input.close();}catch(IOException ignored){} reader.shutdownNow(); }
    }

    private static LettuceConnectionFactory factory(int port) {
        var factory=new LettuceConnectionFactory("127.0.0.1",port);
        factory.setValidateConnection(true);factory.afterPropertiesSet();factory.start();return factory;
    }

    private static RedisMessageListenerContainer listener(RedisConnectionFactory factory,
                                                           SupportRealtimeRedisFanout fanout,String channel) {
        var container=new RedisMessageListenerContainer();container.setConnectionFactory(factory);
        container.addMessageListener(fanout,new ChannelTopic(channel));return container;
    }

    private static void awaitListening(RedisMessageListenerContainer listener) throws InterruptedException {
        long deadline=System.nanoTime()+Duration.ofSeconds(5).toNanos();
        while(!listener.isListening()&&System.nanoTime()<deadline) Thread.sleep(20);
        assertTrue(listener.isListening(),"Redis Pub/Sub listener should be active before publishing");
    }

    private static ApplicationEventPublisher discardEvents() {
        return new ApplicationEventPublisher() {
            @Override public void publishEvent(ApplicationEvent event) { }
            @Override public void publishEvent(Object event) { }
        };
    }

    private static ApplicationEventPublisher captureRelayed(
            AtomicReference<SupportRealtimeRedisFanout.RelayedChange> received,CountDownLatch delivered) {
        return new ApplicationEventPublisher() {
            @Override public void publishEvent(ApplicationEvent event) { }
            @Override public void publishEvent(Object event) {
                if(event instanceof SupportRealtimeRedisFanout.RelayedChange change) {
                    received.set(change);delivered.countDown();
                }
            }
        };
    }

    private static void destroy(LettuceConnectionFactory factory) {
        try { factory.destroy(); } catch(RuntimeException ignored) { }
    }
}
