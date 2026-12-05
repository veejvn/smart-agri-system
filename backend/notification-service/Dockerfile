FROM maven:3.9.15-eclipse-temurin-25-alpine AS build
WORKDIR /app
COPY pom.xml ./
COPY platform-common/pom.xml ./platform-common/
COPY platform-common/common-core/pom.xml ./platform-common/common-core/
COPY platform-common/common-web/pom.xml ./platform-common/common-web/
COPY platform-common/common-data-jpa/pom.xml ./platform-common/common-data-jpa/
COPY platform-common/common-messaging/pom.xml ./platform-common/common-messaging/
COPY discovery-service/pom.xml ./discovery-service/
COPY api-gateway/pom.xml ./api-gateway/
COPY auth-service/pom.xml ./auth-service/
COPY user-service/pom.xml ./user-service/
COPY crop-service/pom.xml ./crop-service/
COPY weather-service/pom.xml ./weather-service/
COPY forum-service/pom.xml ./forum-service/
COPY notification-service/pom.xml ./notification-service/

COPY platform-common/ ./platform-common/
COPY notification-service/src ./notification-service/src
RUN mvn -B -ntp -pl notification-service -am package -DskipTests

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl && addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/notification-service/target/*.jar app.jar
USER spring:spring
EXPOSE 8086
ENTRYPOINT ["java", "-jar", "app.jar"]
