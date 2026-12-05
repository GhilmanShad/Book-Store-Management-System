FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY source/pom.xml .
COPY source/src src
RUN mvn -B clean package
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/target/bookstore-0.2.0.jar app.jar
RUN mkdir data && chown -R 10001:10001 /app
USER 10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]
