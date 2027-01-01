# Build stage: JDK 17 + Gradle Wrapper to compile the application
FROM eclipse-temurin:17-jdk-alpine AS build

WORKDIR /app

# Copy Gradle wrapper and build metadata first to cache the Gradle distribution
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle ./gradle
RUN chmod +x ./gradlew && ./gradlew --version --no-daemon

# Copy source code and package the Spring Boot executable JAR
COPY src ./src
RUN ./gradlew bootJar --no-daemon

# Runtime stage: only Java 17 JRE is needed to run the JAR
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# Copy the built JAR from the build stage
COPY --from=build /app/build/libs/*.jar app.jar

# Create a dedicated Linux user and group for the application
RUN addgroup -S spring && adduser -S spring -G spring

# Run the application using the newly created user
USER spring

# Spring Boot application port
EXPOSE 8080

# Start the application
ENTRYPOINT ["java", "-jar", "app.jar"]
