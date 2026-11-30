# Generic multi-stage Dockerfile for all BookBee services.
# Build with: docker build --build-arg MODULE=<module-name> .
FROM maven:3.9.9-eclipse-temurin-17 AS build
ARG MODULE
WORKDIR /build
COPY . .
RUN mvn -pl ${MODULE} -am clean package -DskipTests -q

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
ARG MODULE
COPY --from=build /build/${MODULE}/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
