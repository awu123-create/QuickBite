FROM maven:3.9-eclipse-temurin-21 AS build

ARG BUILD_MODE=release

WORKDIR /app

COPY pom.xml ./
COPY src ./src
RUN if [ "$BUILD_MODE" = "debug" ]; then \
        mvn -B -DskipTests package; \
    else \
        mvn -B package; \
    fi

FROM eclipse-temurin:21-jre

WORKDIR /app

RUN useradd --system --uid 10001 quickbite \
    && chown quickbite:quickbite /app

COPY --from=build --chown=quickbite:quickbite \
    /app/target/quickbite-backend-*.jar /app/app.jar

USER quickbite

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
