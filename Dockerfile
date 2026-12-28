FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
RUN mvn --batch-mode package
FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY --from=build /app/target/ai-code-review-modernization-platform-0.2.0.jar app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar","--server.address=0.0.0.0"]
