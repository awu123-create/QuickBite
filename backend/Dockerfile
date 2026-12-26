FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /app

COPY mvnw ./
COPY .mvn ./.mvn
COPY pom.xml ./
COPY src ./src
RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre

WORKDIR /app

RUN useradd --system --uid 10001 quickbite \
    && chown quickbite:quickbite /app

COPY --from=build --chown=quickbite:quickbite \
    /app/target/quickbite-backend-*.jar /app/app.jar

USER quickbite

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
