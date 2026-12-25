FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml maven-settings.xml ./
COPY src ./src
RUN mvn -B -s maven-settings.xml -DskipTests \
    -Dmaven.wagon.http.retryHandler.count=5 \
    -Dmaven.wagon.http.retryHandler.requestSentEnabled=true \
    package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=build /app/target/payment-gateway-service-0.1.0-SNAPSHOT.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
