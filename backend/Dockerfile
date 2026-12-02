FROM eclipse-temurin:21-jdk-alpine AS builder

WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
RUN chmod +x mvnw && ./mvnw --batch-mode package -DskipTests

FROM eclipse-temurin:21-jre-alpine

RUN addgroup -S legatum && adduser -S legatum -G legatum
WORKDIR /app
COPY --from=builder /workspace/target/*.jar app.jar
USER legatum
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
