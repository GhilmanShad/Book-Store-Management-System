FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY source/pom.xml .
COPY source/src src
RUN mvn -B clean package
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/target/bookstore-0.3.0.jar app.jar
COPY deployment/start-container.sh /app/start-container.sh
RUN apt-get update \
    && apt-get install -y --no-install-recommends util-linux \
    && rm -rf /var/lib/apt/lists/* \
    && mkdir -m 0700 /app/data \
    && chown 10001:10001 /app/data
EXPOSE 8080
ENTRYPOINT ["/bin/sh","/app/start-container.sh"]
