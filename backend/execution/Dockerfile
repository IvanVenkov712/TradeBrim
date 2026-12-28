FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /workspace

COPY .mvn/wrapper/maven-wrapper.properties .mvn/wrapper/
COPY mvnw pom.xml ./
COPY src/main/ src/main/
RUN sh ./mvnw -B -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

COPY --from=build /workspace/target/execution-*.jar /app/execution.jar

ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080
USER 10001:10001

ENTRYPOINT ["java", "-jar", "/app/execution.jar"]
