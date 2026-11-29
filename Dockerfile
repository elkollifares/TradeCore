FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY tradecore-common/pom.xml tradecore-common/pom.xml
COPY trading-service/pom.xml trading-service/pom.xml
COPY risk-service/pom.xml risk-service/pom.xml
COPY account-settlement-service/pom.xml account-settlement-service/pom.xml
COPY ai-assistant-service/pom.xml ai-assistant-service/pom.xml
COPY api-gateway/pom.xml api-gateway/pom.xml
COPY e2e-tests/pom.xml e2e-tests/pom.xml
RUN mvn -B -pl api-gateway -am -DskipTests dependency:go-offline
COPY tradecore-common/src tradecore-common/src
COPY api-gateway/src api-gateway/src
RUN mvn -B -pl api-gateway -am -DskipTests package

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 app
COPY --from=build /workspace/api-gateway/target/api-gateway-*.jar /app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java","-XX:MaxRAMPercentage=75","-jar","/app.jar"]
