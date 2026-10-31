package org.backend.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.common.config.SecurityConfig;
import org.backend.common.config.WebConfig;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.common.security.*;
import org.backend.permission.entity.Permission;
import org.backend.role.entity.Role;
import org.backend.support.controller.SupportExceptionAdvice;
import org.backend.support.controller.SupportStreamController;
import org.backend.support.model.SupportModels.Account;
import org.backend.support.model.SupportTypes.Mode;
import org.backend.support.realtime.*;
import org.backend.support.repository.SupportRepository;
import org.backend.support.security.SupportAccessPolicy;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.repository.UserSettingRepository;
import org.junit.jupiter.api.*;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.liquibase.LiquibaseAutoConfiguration;
import org.springframework.boot.autoconfigure.mail.MailSenderAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;
import static org.backend.support.realtime.SupportChangePublisher.*;

/** Real embedded servlet server, production filter chain and signed JWTs; no app DB/config/seed jobs. */
@Timeout(20)
class SupportSseHttpTest {
    @TestConfiguration
    @EnableAutoConfiguration(exclude={DataSourceAutoConfiguration.class,HibernateJpaAutoConfiguration.class,
            JpaRepositoriesAutoConfiguration.class,LiquibaseAutoConfiguration.class,RedisAutoConfiguration.class,
            RedisRepositoriesAutoConfiguration.class,MailSenderAutoConfiguration.class,UserDetailsServiceAutoConfiguration.class})
    @Import({SecurityConfig.class,WebConfig.class,ErrorMessageLanguage.class,JwtAuthenticationFilter.class,
            CustomAuthenticationEntryPoint.class,CustomAccessDeniedHandler.class,SupportAccessPolicy.class,
            SupportRealtimeProperties.class,SupportStreamAuthorization.class,SupportStreamBroker.class,
            SupportStreamController.class,SupportExceptionAdvice.class})
    static class Config {
        @Bean UserRepository users() { return mock(UserRepository.class); }
        @Bean UserSettingRepository settings() { return mock(UserSettingRepository.class); }
        @Bean SupportRepository supportRepository() { return mock(SupportRepository.class); }
        @Bean JwtProperties jwtProperties() {
            var properties=new JwtProperties();properties.setSecret("support-stream-fixture-signing-key-only-0123456789-abcdefghijklmnopqrstuvwxyz");
            properties.setAccessTokenExpirationMs(60_000);properties.setRefreshTokenExpirationMs(120_000);return properties;
        }
        @Bean JwtService jwt(JwtProperties properties) { return new JwtService(properties); }
    }
    ServletWebServerApplicationContext app;
    HttpClient http;
    String base;
    ObjectMapper json;
    SupportStreamBroker broker;
    Object previousResolver;
    final List<Stream> streams=new ArrayList<>();
    final Map<Long,User> users=new ConcurrentHashMap<>();
    final Map<Long,Account> accounts=new ConcurrentHashMap<>();

    @BeforeEach void startIsolatedHttpServer() {
        previousResolver=ReflectionTestUtils.getField(ErrorMessageLanguage.class,"instance");
        var application=new SpringApplication(Config.class);application.setBannerMode(Banner.Mode.OFF);application.setLogStartupInfo(false);
        app=(ServletWebServerApplicationContext)application.run("--spring.config.name=support-isolated-stream-test",
                "--server.address=127.0.0.1","--server.port=0","--server.shutdown=immediate","--support.enabled=true","--support.realtime.enabled=true",
                "--support.realtime.heartbeat-millis=1000","--support.realtime.max-connections-per-user=2",
                "--support.realtime.max-connection-millis=30000","--support.realtime.allowed-origins[0]=https://admin.example.invalid",
                "--spring.main.allow-bean-definition-overriding=false");
        base="http://127.0.0.1:"+app.getWebServer().getPort();json=app.getBean(ObjectMapper.class);broker=app.getBean(SupportStreamBroker.class);
        fixture(1,UserRole.EMPLOYER,Set.of());fixture(2,UserRole.JOB_SEEKER,Set.of());fixture(3,UserRole.EMPLOYER,Set.of());
        fixture(10,UserRole.ADMIN,Set.of("support_read","support_reply","support_manage"));fixture(11,UserRole.ADMIN,Set.of("support_read"));
        fixture(12,UserRole.EMPLOYER,Set.of("support_read","support_reply","support_manage"));
        when(app.getBean(UserRepository.class).findByIdWithRolesAndPermissions(anyLong())).thenAnswer(call->Optional.ofNullable(users.get(call.getArgument(0))));
        when(app.getBean(SupportRepository.class).account(anyLong())).thenAnswer(call->accounts.get(call.getArgument(0)));
        http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).version(HttpClient.Version.HTTP_1_1).build();
    }
    private void fixture(long id,UserRole role,Set<String> grants) {
        var permissions=grants.stream().map(name->Permission.builder().name(name).build()).collect(java.util.stream.Collectors.toSet());
        users.put(id,User.builder().id(id).email("fixture"+id+"@example.invalid").fullName("Fixture "+id).role(role).active(true).emailVerified(true)
                .roles(Set.of(Role.builder().name("ADMIN").permissions(permissions).build())).build());
        accounts.put(id,new Account(id,"Fixture "+id,role,true,true,false,grants));
    }
    @AfterEach void stop() {
        for(Stream stream:streams) stream.close();
        if(app!=null) { broker.stop();app.close();assertEquals(0,broker.connectionCount()); }
        if(http!=null) http.shutdownNow();
        ReflectionTestUtils.setField(ErrorMessageLanguage.class,"instance",previousResolver);
    }
    String token(long actor,long ttlMillis) {
        app.getBean(JwtProperties.class).setAccessTokenExpirationMs(ttlMillis);
        return app.getBean(JwtService.class).generateAccessToken(users.get(actor));
    }
    HttpRequest.Builder request(String path,String token) {
        var builder=HttpRequest.newBuilder(URI.create(base+path)).timeout(Duration.ofSeconds(10)).header("Accept","text/event-stream");
        return token==null?builder:builder.header("Authorization","Bearer "+token);
    }
    Stream open(long actor,boolean admin) throws Exception { return open(actor,admin,60_000,null); }
    Stream open(long actor,boolean admin,long ttl,String lastId) throws Exception {
        var builder=request(admin?"/api/v1/admin/support/stream":"/api/v1/support/stream",token(actor,ttl));
        if(lastId!=null) builder.header("Last-Event-ID",lastId);
        var response=http.send(builder.GET().build(),HttpResponse.BodyHandlers.ofInputStream());
        Stream stream=new Stream(response.body());streams.add(stream);
        assertEquals(200,response.statusCode());assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("text/event-stream"));
        assertEquals("no-store, no-transform",response.headers().firstValue("Cache-Control").orElse(""));
        var ready=stream.next(3_000);
        assertEquals("support.ready",ready.name());assertTrue(ready.data().get("resyncRequired").asBoolean());return stream;
    }
    void publish(long owner,long conversation) {
        app.publishEvent(new CommittedChange(UUID.randomUUID(),Type.CONVERSATION_CHANGED,conversation,owner,null,null,1,3,2));
    }
    void publishMessage(long owner,long conversation,Long assignee,boolean assigneeEligible,long messageSeq) {
        app.publishEvent(new CommittedChange(UUID.randomUUID(),Type.CONVERSATION_CHANGED,conversation,owner,null,null,
                messageSeq,messageSeq,messageSeq,assignee,assigneeEligible,true));
    }
    @Test void committedHintsReachOnlyTheOwnerAndEligibleAdminWithoutContentOrIdentityLeak() throws Exception {
        Stream owner=open(1,false),stranger=open(3,false),admin=open(10,true);
        publish(1,42);var userEvent=owner.next(3_000);var adminEvent=admin.next(3_000);
        assertEquals("support.changed",userEvent.name());assertEquals(userEvent.data(),adminEvent.data());
        assertEquals("42",userEvent.data().get("conversationId").asText());assertEquals("3",userEvent.data().get("lastMessageSeq").asText());
        Set<String> keys=new HashSet<>();userEvent.data().fieldNames().forEachRemaining(keys::add);
        assertEquals(Set.of("eventId","type","conversationId","stateVersion","lastMessageSeq","lastEventSeq"),keys);
        assertNull(stranger.events.poll(300,TimeUnit.MILLISECONDS));
    }
    @Test void readStateChangeOnlyReachesTheSameReaderTabs() throws Exception {
        Stream first=open(10,true),second=open(10,true),otherAdmin=open(11,true),owner=open(1,false);
        app.publishEvent(new CommittedChange(UUID.randomUUID(),Type.READ_STATE_CHANGED,42,1,10L,Mode.ADMIN,1,3,2));
        assertEquals("READ_STATE_CHANGED",first.next(3_000).data().get("type").asText());second.next(3_000);
        assertNull(otherAdmin.events.poll(250,TimeUnit.MILLISECONDS));assertNull(owner.events.poll(250,TimeUnit.MILLISECONDS));
    }
    @Test void sharedQueueMessagesReachAllAdminsButAssignedMessagesOnlyReachTheAssignee() throws Exception {
        Stream assignee=open(10,true),otherAdmin=open(11,true),owner=open(1,false);
        publishMessage(1,42,null,false,1);
        assignee.next(3_000);otherAdmin.next(3_000);owner.next(3_000);

        publishMessage(1,42,10L,true,2);
        assertEquals("support.changed",assignee.next(3_000).name());
        assertEquals("support.changed",owner.next(3_000).name());
        assertNull(otherAdmin.events.poll(300,TimeUnit.MILLISECONDS));

        app.publishEvent(new CommittedChange(UUID.randomUUID(),Type.CONVERSATION_CHANGED,42,1,null,null,
                2,2,3,10L,true,false));
        assertEquals("support.changed",assignee.next(3_000).name());
        assertEquals("support.changed",otherAdmin.next(3_000).name());
    }
    @Test void revokedPermissionAndInactiveRequesterStopReceivingEvenWithTheSameSignedToken() throws Exception {
        Stream admin=open(10,true),owner=open(1,false);
        accounts.put(10L,new Account(10,"Fixture 10",UserRole.ADMIN,true,true,false,Set.of()));
        accounts.put(1L,new Account(1,"Fixture 1",UserRole.EMPLOYER,false,true,false,Set.of()));
        publish(1,42);
        await(()->broker.connectionCount()==0,4_000);assertNull(admin.events.poll(100,TimeUnit.MILLISECONDS));assertNull(owner.events.poll(100,TimeUnit.MILLISECONDS));
    }
    @Test void idleAccessExpiryClosesTheStreamAndReconnectRequiresFreshAuthentication() throws Exception {
        Stream stream=open(2,false,3_000,null);
        await(()->broker.connectionCount()==0,6_000);assertNull(stream.events.poll(100,TimeUnit.MILLISECONDS));
        Stream fresh=open(2,false,60_000,"old-event-id");publish(2,52);assertEquals("52",fresh.next(3_000).data().get("conversationId").asText());
    }
    @Test void originAllowlistAndQueryTokenRejectionKeepTheEndpointPrivate() throws Exception {
        String token=token(10,60_000);
        var denied=http.send(request("/api/v1/admin/support/stream",token).header("Origin","https://untrusted.example.invalid").GET().build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(403,denied.statusCode());assertEquals("SUPPORT_STREAM_ORIGIN_DENIED",json.readTree(denied.body()).get("data").get("code").asText());
        var query=http.send(request("/api/v1/admin/support/stream?access_token=not-accepted",token).GET().build(),HttpResponse.BodyHandlers.ofString());assertEquals(400,query.statusCode());
        var allowed=http.send(request("/api/v1/admin/support/stream",token).header("Origin","https://admin.example.invalid").GET().build(),HttpResponse.BodyHandlers.ofInputStream());
        assertEquals(200,allowed.statusCode());allowed.body().close();
    }
    @Test void refreshTokensAnonymousCallsAndFakeAdminRoleCannotSubscribe() throws Exception {
        assertEquals(401,http.send(request("/api/v1/support/stream",null).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
        String refresh=app.getBean(JwtService.class).generateRefreshToken(users.get(1L));
        assertEquals(401,http.send(request("/api/v1/support/stream",refresh).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals(403,http.send(request("/api/v1/admin/support/stream",token(12,60_000)).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals(403,http.send(request("/api/v1/support/stream",token(10,60_000)).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals(0,broker.connectionCount());
    }
    @Test void perAccountConnectionLimitIsEnforcedAndServerShutdownCleansUp() throws Exception {
        open(1,false);open(1,false);
        var limited=http.send(request("/api/v1/support/stream",token(1,60_000)).GET().build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(429,limited.statusCode());assertEquals(2,broker.connectionCount());
        broker.stop();assertEquals(0,broker.connectionCount());
    }
    @Test void disconnectedClientIsRemovedByHeartbeatWithoutANewBusinessMessage() throws Exception {
        Stream stream=open(2,false);stream.close();await(()->broker.connectionCount()==0,6_000);
    }

    private static void await(BooleanSupplier condition,long timeoutMillis) throws Exception {
        long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while(!condition.getAsBoolean()&&System.nanoTime()<deadline) Thread.sleep(20);
        assertTrue(condition.getAsBoolean(),"Timed out waiting for stream cleanup");
    }
    private record Event(String name,JsonNode data) { }
    private final class Stream implements AutoCloseable {
        final InputStream input;
        final BlockingQueue<Event> events=new LinkedBlockingQueue<>();
        final ExecutorService reader=Executors.newSingleThreadExecutor();
        Stream(InputStream input) {
            this.input=input;
            reader.submit(()->{
                try(var lines=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))) {
                    String name=null;StringBuilder data=new StringBuilder();String line;
                    while((line=lines.readLine())!=null) {
                        if(line.startsWith("event:")) name=line.substring(6).strip();
                        else if(line.startsWith("data:")) data.append(line.substring(5).strip());
                        else if(line.isEmpty()) {
                            if(name!=null&&!data.isEmpty()) events.offer(new Event(name,json.readTree(data.toString())));
                            name=null;data.setLength(0);
                        }
                    }
                } catch(IOException ignored) { }
            });
        }
        Event next(long millis) throws Exception { Event event=events.poll(millis,TimeUnit.MILLISECONDS);assertNotNull(event,"Expected SSE event");return event; }
        public void close() { try{input.close();}catch(IOException ignored){} reader.shutdownNow(); }
    }
}
