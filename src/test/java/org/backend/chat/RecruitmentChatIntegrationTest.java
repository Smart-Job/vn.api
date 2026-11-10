package org.backend.chat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import liquibase.integration.spring.SpringLiquibase;
import org.backend.common.config.OpenApiConfig;
import org.backend.common.config.SecurityConfig;
import org.backend.common.exception.GlobalExceptionHandler;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.common.security.*;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.repository.UserRepository;
import org.backend.user.repository.UserSettingRepository;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.*;
import org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.*;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.liquibase.LiquibaseAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/** Full HTTP + real WebSocket + migration/native SQL on an empty loopback PostgreSQL cluster. */
@EnabledIfSystemProperty(named="chat.test.jdbc-url",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/chat_test")
@SpringBootTest(classes=RecruitmentChatIntegrationTest.Config.class,webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties={"app.chat.enabled=true","spring.config.import=","management.health.redis.enabled=false",
                "app.jwt.secret=isolated-recruitment-chat-test-secret-at-least-64-characters-long-2026",
                "app.jwt.access-token-expiration-ms=60000","app.jwt.refresh-token-expiration-ms=120000"})
@Timeout(45)
class RecruitmentChatIntegrationTest {
    private static Object previousMessageResolver;
    @BeforeAll static void rememberResolver() {
        previousMessageResolver=org.springframework.test.util.ReflectionTestUtils.getField(ErrorMessageLanguage.class,"instance");
    }
    @AfterAll static void restoreResolver() {
        org.springframework.test.util.ReflectionTestUtils.setField(ErrorMessageLanguage.class,"instance",previousMessageResolver);
    }
    @Configuration
    @EnableAutoConfiguration(exclude={JpaRepositoriesAutoConfiguration.class,HibernateJpaAutoConfiguration.class,
            RedisAutoConfiguration.class,RedisRepositoriesAutoConfiguration.class,LiquibaseAutoConfiguration.class})
    @EnableScheduling
    @Import({ChatController.class,ChatService.class,ChatRepository.class,ChatRealtime.class,ChatSocketAuthentication.class,
            ChatWebSocketConfiguration.class,SecurityConfig.class,JwtAuthenticationFilter.class,JwtService.class,
            CustomAccessDeniedHandler.class,CustomAuthenticationEntryPoint.class,GlobalExceptionHandler.class,
            OpenApiConfig.class,ErrorMessageLanguage.class})
    static class Config {
        @Bean DataSource dataSource() {
            String url=System.getProperty("chat.test.jdbc-url","");
            assertTrue(url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/chat_test"));
            var source=new DriverManagerDataSource(url,"chat_test_user","");
            var db=new JdbcTemplate(source);
            assertEquals(0,db.queryForObject("SELECT count(*) FROM information_schema.tables WHERE table_schema='public'",Integer.class),
                    "Only an empty disposable cluster may be used");
            db.execute("""
                CREATE TABLE users(id bigint PRIMARY KEY,email text,full_name text,role text,avatar_file_id bigint,
                    active boolean DEFAULT true,email_verified boolean DEFAULT true,is_deleted boolean DEFAULT false);
                CREATE TABLE companies(id bigint PRIMARY KEY,owner_user_id bigint,name text,is_deleted boolean DEFAULT false);
                CREATE TABLE employer_posts(id bigint PRIMARY KEY,company_id bigint,employer_id bigint,is_deleted boolean DEFAULT false);
                CREATE TABLE applications(id bigint PRIMARY KEY,post_id bigint,candidate_id bigint,status text,is_deleted boolean DEFAULT false);
                INSERT INTO users(id,email,full_name,role) VALUES
                    (1,'employer@test.invalid','Employer','EMPLOYER'),(2,'candidate@test.invalid','Candidate','JOB_SEEKER'),
                    (3,'other@test.invalid','Other candidate','JOB_SEEKER'),(4,'admin@test.invalid','Admin','ADMIN');
                INSERT INTO companies VALUES(1,1,'Chat test company',false);
                INSERT INTO employer_posts VALUES(1,1,1,false),(2,1,1,false);
                INSERT INTO applications VALUES(1,1,2,'APPLIED',false),(2,2,2,'WITHDRAWN',false);
                """);
            return source;
        }
        @Bean SpringLiquibase chatMigration(DataSource source) {
            var migration=new SpringLiquibase();
            migration.setDataSource(source);
            migration.setChangeLog("classpath:db/changelog/chat/db.changelog-chat.yaml");
            return migration;
        }
        @Bean JwtProperties jwtProperties() {
            var properties=new JwtProperties();
            properties.setSecret("isolated-recruitment-chat-test-secret-at-least-64-characters-long-2026");
            properties.setAccessTokenExpirationMs(60000);
            properties.setRefreshTokenExpirationMs(120000);
            return properties;
        }
        @Bean UserRepository userRepository(DataSource source) {
            var repository=mock(UserRepository.class);
            when(repository.findByIdWithRolesAndPermissions(anyLong())).thenAnswer(call->{
                long id=call.getArgument(0);
                return new JdbcTemplate(source).query("SELECT * FROM users WHERE id=? AND NOT is_deleted",(r,n)->User.builder()
                        .id(r.getLong("id")).email(r.getString("email")).fullName(r.getString("full_name"))
                        .role(UserRole.valueOf(r.getString("role"))).active(r.getBoolean("active"))
                        .emailVerified(r.getBoolean("email_verified")).build(),id).stream().findFirst();
            });
            return repository;
        }
        @Bean UserSettingRepository userSettingRepository() {return mock(UserSettingRepository.class);}
        @Bean UserService users(UserRepository repository) {
            var users=mock(UserService.class);
            when(users.getCurrentUserLogin()).thenAnswer(c->{
                var principal=(CurrentUserPrincipal)SecurityContextHolder.getContext().getAuthentication().getPrincipal();
                return repository.findByIdWithRolesAndPermissions(principal.id()).orElseThrow();
            });
            return users;
        }
    }

    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired JwtService jwt;
    @Autowired UserRepository users;
    @Autowired SpringLiquibase chatMigration;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @BeforeEach void reset() {
        db.execute("TRUNCATE recruitment_chat_messages,recruitment_chat_conversations RESTART IDENTITY");
        db.update("UPDATE users SET active=true,email_verified=true,is_deleted=false");
    }

    @Test void conversationSurvivesReloadAndBothSidesShareHistoryAndReadCursors() throws Exception {
        long id=open(1,1);
        assertEquals(id,open(2,2)); // Same pair across applications, even a withdrawn application.
        send(1,id,"Employer question",UUID.randomUUID());
        var inbox=data(call(2,"GET","/api/v1/chat/conversations",null,200));
        assertEquals(1,inbox.path("unreadMessages").asInt());
        assertEquals("Employer question",inbox.path("items").get(0).path("lastMessage").path("content").asText());
        send(2,id,"Candidate reply",UUID.randomUUID());
        var history=data(call(2,"GET","/api/v1/chat/conversations/"+id+"/messages",null,200));
        assertEquals(2,history.path("items").size());
        assertEquals("Candidate reply",history.path("items").get(1).path("content").asText());
        assertEquals(0,data(call(2,"PATCH","/api/v1/chat/conversations/"+id+"/read",Map.of("throughSequence",2),200)).path("unreadCount").asInt());
        assertEquals(1,data(call(1,"GET","/api/v1/chat/conversations",null,200)).path("unreadMessages").asInt());
        assertEquals(1,db.queryForObject("SELECT count(*) FROM recruitment_chat_conversations",Integer.class));
    }

    @Test void rejectsForeignApplicationsAndConversationAccessAndNonChatRoles() throws Exception {
        long id=open(1,1);
        call(3,"POST","/api/v1/chat/conversations",Map.of("applicationId",1),404);
        call(3,"GET","/api/v1/chat/conversations/"+id+"/messages",null,404);
        call(3,"POST","/api/v1/chat/conversations/"+id+"/messages",Map.of("clientMessageId",UUID.randomUUID(),"content","intrusion"),404);
        call(3,"PATCH","/api/v1/chat/conversations/"+id+"/read",Map.of("throughSequence",0),404);
        call(4,"GET","/api/v1/chat/conversations",null,403);
        call(0,"GET","/api/v1/chat/conversations",null,401);
        assertEquals(0,data(call(3,"GET","/api/v1/chat/conversations",null,200)).path("totalItems").asInt());
    }

    @Test void retriesDoNotDuplicateOrChangeMessages() throws Exception {
        long id=open(1,1);
        UUID key=UUID.randomUUID();
        long first=send(1,id,"Retry safe",key).path("id").asLong();
        assertEquals(first,send(1,id,"Retry safe",key).path("id").asLong());
        call(1,"POST","/api/v1/chat/conversations/"+id+"/messages",Map.of("clientMessageId",key,"content","Changed"),409);
        assertEquals(1,db.queryForObject("SELECT count(*) FROM recruitment_chat_messages",Integer.class));
        call(1,"POST","/api/v1/chat/conversations/"+id+"/messages",Map.of("clientMessageId",UUID.randomUUID(),"content","   "),400);
    }

    @Test void concurrentMessagesHaveContinuousSequencesAndDoNotLoseWrites() throws Exception {
        long id=open(1,1);
        try(var pool=Executors.newFixedThreadPool(4)) {
            var jobs=new ArrayList<Future<JsonNode>>();
            for(int i=0;i<12;i++) {
                final int number=i;
                jobs.add(pool.submit(()->send(number%2+1,id,"Message "+number,UUID.randomUUID())));
            }
            for(var job:jobs) job.get(15,TimeUnit.SECONDS);
        }
        assertEquals(java.util.stream.LongStream.rangeClosed(1,12).boxed().toList(),
                db.queryForList("SELECT sequence FROM recruitment_chat_messages ORDER BY sequence",Long.class));
    }

    @Test void concurrentOpenReusesPairAndMigrationIsRepeatableWithoutUpdatingBusinessRecords() throws Exception {
        var ids=new HashSet<Long>();
        try(var pool=Executors.newFixedThreadPool(4)) {
            var jobs=new ArrayList<Future<Long>>();
            for(int i=0;i<8;i++) {final int n=i;jobs.add(pool.submit(()->open(n%2+1,n%2+1)));}
            for(var job:jobs)ids.add(job.get(15,TimeUnit.SECONDS));
        }
        assertEquals(1,ids.size());
        chatMigration.afterPropertiesSet();
        assertEquals(4,db.queryForObject("SELECT count(*) FROM users",Integer.class));
        assertEquals(2,db.queryForObject("SELECT count(*) FROM applications",Integer.class));
        assertEquals(List.of("APPLIED","WITHDRAWN"),db.queryForList("SELECT status FROM applications ORDER BY id",String.class));
    }

    @Test void cursorPagingAndReadReceiptDoNotSkipNewUnreadMessages() throws Exception {
        long id=open(1,1);
        for(int i=1;i<=5;i++) send(1,id,"Message "+i,UUID.randomUUID());
        var latest=data(call(2,"GET","/api/v1/chat/conversations/"+id+"/messages?size=2",null,200));
        assertEquals(4,latest.path("items").get(0).path("sequence").asInt());
        assertTrue(latest.path("hasMore").asBoolean());
        var older=data(call(2,"GET","/api/v1/chat/conversations/"+id+"/messages?beforeSequence=4&size=2",null,200));
        assertEquals(2,older.path("items").get(0).path("sequence").asInt());
        var catchup=data(call(2,"GET","/api/v1/chat/conversations/"+id+"/messages?afterSequence=3&size=2",null,200));
        assertEquals(4,catchup.path("items").get(0).path("sequence").asInt());
        assertFalse(catchup.path("hasMore").asBoolean());
        assertEquals(2,data(call(2,"PATCH","/api/v1/chat/conversations/"+id+"/read",Map.of("throughSequence",3),200)).path("unreadCount").asInt());
        assertEquals(3,data(call(2,"PATCH","/api/v1/chat/conversations/"+id+"/read",Map.of("throughSequence",1),200)).path("throughSequence").asInt());
        call(2,"PATCH","/api/v1/chat/conversations/"+id+"/read",Map.of("throughSequence",6),400);
        call(2,"GET","/api/v1/chat/conversations/"+id+"/messages?beforeSequence=3&afterSequence=1",null,400);
    }

    @Test void twoRealWebSocketsReceiveMessagesReadReceiptsAndPresenceWithoutLeaks() throws Exception {
        long id=open(1,1);
        try(var employer=socket(1);var candidate=socket(2);var outsider=socket(3)) {
            assertTrue(data(call(1,"GET","/api/v1/chat/conversations",null,200)).path("items").get(0).path("peerOnline").asBoolean());
            var message=send(1,id,"Live delivery",UUID.randomUUID());
            assertEquals(message.path("id").asLong(),candidate.event("message.created").path("data").path("id").asLong());
            assertEquals(message.path("id").asLong(),employer.event("message.created").path("data").path("id").asLong());
            call(2,"PATCH","/api/v1/chat/conversations/"+id+"/read",Map.of("throughSequence",1),200);
            assertEquals(1,employer.event("conversation.read").path("data").path("throughSequence").asInt());
            assertNull(outsider.frames.poll(300,TimeUnit.MILLISECONDS));
            try(var secondTab=socket(2)) {
                candidate.close();
                assertTrue(data(call(1,"GET","/api/v1/chat/conversations",null,200)).path("items").get(0).path("peerOnline").asBoolean());
            }
            var offline=employer.event("presence.changed",f->!f.path("data").path("online").asBoolean());
            assertEquals(2,offline.path("data").path("userId").asInt());
        }
    }

    @Test void refreshTokenCannotAuthenticateSocketAndBlockedUsersCannotSend() throws Exception {
        long id=open(1,1);
        var listener=new Socket();
        listener.socket=http.newWebSocketBuilder().buildAsync(URI.create("ws://127.0.0.1:"+port+"/ws/chat"),listener).join();
        listener.socket.sendText(json.writeValueAsString(Map.of("type","AUTH","token",jwt.generateRefreshToken(user(2)))),true).join();
        assertEquals(1008,listener.closed.get(5,TimeUnit.SECONDS));
        try(var candidate=socket(2)) {
            db.update("UPDATE users SET active=false WHERE id=2");
            call(2,"GET","/api/v1/chat/conversations",null,401);
            call(1,"POST","/api/v1/chat/conversations/"+id+"/messages",Map.of("clientMessageId",UUID.randomUUID(),"content","Blocked peer"),403);
            assertEquals(1008,candidate.closed.get(10,TimeUnit.SECONDS));
        }
    }

    @Test void swaggerHasExactlyFiveChatOperationsWithDistinctSchemas() throws Exception {
        var api=call(0,"GET","/v3/api-docs",null,200);
        int count=0;
        var fields=api.path("paths").fields();
        while(fields.hasNext()) {var item=fields.next();if(item.getKey().startsWith("/api/v1/chat/"))count+=item.getValue().size();}
        assertEquals(5,count);
        assertTrue(api.path("components").path("schemas").has("RecruitmentChatMessage"));
        assertTrue(api.path("components").path("schemas").has("RecruitmentChatInbox"));
        java.nio.file.Files.createDirectories(java.nio.file.Path.of("target"));
        java.nio.file.Files.writeString(java.nio.file.Path.of("target/recruitment-chat-openapi.json"),json.writeValueAsString(api));
    }

    private User user(long id) {return users.findByIdWithRolesAndPermissions(id).orElseThrow();}
    private JsonNode data(JsonNode node) {return node.path("data");}
    private long open(long actor,long application) throws Exception {return data(call(actor,"POST","/api/v1/chat/conversations",Map.of("applicationId",application),200)).path("id").asLong();}
    private JsonNode send(long actor,long id,String content,UUID key) throws Exception {
        return data(call(actor,"POST","/api/v1/chat/conversations/"+id+"/messages",Map.of("clientMessageId",key,"content",content),200));
    }
    private JsonNode call(long actor,String method,String path,Object body,int status) throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(15));
        if(actor>0) request.header("Authorization","Bearer "+jwt.generateAccessToken(user(actor)));
        request.header("Content-Type","application/json").method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        var response=http.send(request.build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(status,response.statusCode(),method+" "+path+" "+response.body());
        return json.readTree(response.body());
    }
    private Socket socket(long actor) throws Exception {
        var listener=new Socket();
        listener.socket=http.newWebSocketBuilder().buildAsync(URI.create("ws://127.0.0.1:"+port+"/ws/chat"),listener).get(5,TimeUnit.SECONDS);
        listener.socket.sendText(json.writeValueAsString(Map.of("type","AUTH","token",jwt.generateAccessToken(user(actor)))),true).join();
        listener.event("ready");
        return listener;
    }
    private class Socket implements WebSocket.Listener,AutoCloseable {
        WebSocket socket;
        final BlockingQueue<JsonNode> frames=new LinkedBlockingQueue<>();
        final CompletableFuture<Integer> closed=new CompletableFuture<>();
        final StringBuilder buffer=new StringBuilder();
        @Override public void onOpen(WebSocket ws) {ws.request(1);}
        @Override public CompletionStage<?> onText(WebSocket ws,CharSequence data,boolean last) {
            buffer.append(data);
            if(last) {try {frames.add(json.readTree(buffer.toString()));}catch(Exception e){closed.completeExceptionally(e);}buffer.setLength(0);}
            ws.request(1);return null;
        }
        @Override public CompletionStage<?> onClose(WebSocket ws,int code,String reason) {closed.complete(code);return null;}
        JsonNode event(String type) throws Exception {return event(type,f->true);}
        JsonNode event(String type,java.util.function.Predicate<JsonNode> match) throws Exception {
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
            while(System.nanoTime()<deadline) {var frame=frames.poll(200,TimeUnit.MILLISECONDS);if(frame!=null && type.equals(frame.path("type").asText()) && match.test(frame))return frame;}
            fail("Missing socket event "+type);return null;
        }
        @Override public void close() {
            if(socket!=null && !socket.isOutputClosed() && !socket.isInputClosed() && !closed.isDone()) {
                try {socket.sendClose(WebSocket.NORMAL_CLOSURE,"test done").join();}
                catch(CompletionException e) {if(!closed.isDone())throw e;}
            }
        }
    }
}
