# Build stage: Maven + Java 17 to compile the application
FROM maven:3.9.9-eclipse-temurin-17 AS build

WORKDIR /app

# Download dependencies separately to improve build caching
COPY pom.xml .
RUN mvn dependency:go-offline

# Copy source code and package the Spring Boot application
COPY src ./src
RUN mvn clean package -DskipTests

# Runtime stage: only Java 17 JRE is needed to run the JAR
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# Copy the built JAR from the build stage
COPY --from=build /app/target/*.jar app.jar

# Create a dedicated Linux user and group for the application
RUN addgroup -S spring && adduser -S spring -G spring

# Run the application using the newly created user
USER spring

# Spring Boot application port
EXPOSE 8080

# Start the application
ENTRYPOINT ["java", "-jar", "app.jar"]
