FROM gradle:9.4.0-jdk25 AS build
USER root
WORKDIR /workspace
ARG MODULE
COPY . .
RUN gradle --no-daemon ":${MODULE}:bootJar" \
    && cp "${MODULE}/build/libs/app.jar" /app.jar

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /app.jar /app/app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
