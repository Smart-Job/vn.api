# Tag cố định: "3.9" trôi theo bản mới và từng kéo về JDK không biên dịch được --release 21.
FROM maven:3.9.9-eclipse-temurin-21 AS build
ENV MAVEN_OPTS="-XX:TieredStopAtLevel=1"
WORKDIR /app
COPY pom.xml .
COPY src ./src
# In ra JDK đang dùng để log build cho biết ngay nếu sai phiên bản.
RUN java -version && mvn -v && mvn -DskipTests package

FROM eclipse-temurin:21.0.12_8-jre
WORKDIR /app

ENV APP_FILE_STORAGE_ROOT_DIR=/var/smart-job/uploads \
    APP_FILE_PUBLIC_URL_PREFIX=/api/v1/files

RUN mkdir -p /var/smart-job/uploads

COPY --from=build /app/target/*.jar app.jar
COPY .env .env

VOLUME ["/var/smart-job/uploads"]
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
