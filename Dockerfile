# 1. Build stage
FROM eclipse-temurin:17.0.21.1_2-jdk AS builder

WORKDIR /app

COPY . .

RUN chmod +x ./gradlew
RUN ./gradlew clean bootJar --no-daemon


# 2. Run stage
FROM eclipse-temurin:17.0.21.1_2-jdk

WORKDIR /app

COPY --from=builder /app/build/libs/*.jar app.jar

ENTRYPOINT ["java", "-jar", "app.jar"]