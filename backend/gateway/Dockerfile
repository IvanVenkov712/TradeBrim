FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /workspace

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY src/ src/
RUN sh ./mvnw -B package -DskipTests \
    && cp target/*.jar /gateway.jar

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

COPY --from=build /gateway.jar ./gateway.jar

ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/gateway.jar"]
