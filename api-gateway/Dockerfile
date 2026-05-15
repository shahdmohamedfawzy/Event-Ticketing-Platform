FROM eclipse-temurin:25.0.2_10-jdk
WORKDIR /app
COPY target/api-gateway-1.0-SNAPSHOT.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
