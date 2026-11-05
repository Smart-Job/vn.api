FROM maven:3.9-eclipse-temurin-21 AS build
ENV MAVEN_OPTS="-XX:TieredStopAtLevel=1"
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -DskipTests package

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
