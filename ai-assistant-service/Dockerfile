FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml README.md ./
COPY docs docs
COPY tradecore-common/pom.xml tradecore-common/pom.xml
COPY trading-service/pom.xml trading-service/pom.xml
COPY risk-service/pom.xml risk-service/pom.xml
COPY account-settlement-service/pom.xml account-settlement-service/pom.xml
COPY ai-assistant-service/pom.xml ai-assistant-service/pom.xml
COPY api-gateway/pom.xml api-gateway/pom.xml
COPY e2e-tests/pom.xml e2e-tests/pom.xml
COPY tradecore-common/src tradecore-common/src
COPY ai-assistant-service/src ai-assistant-service/src
RUN --mount=type=cache,id=tradecore-maven,target=/root/.m2,sharing=locked \
    mvn -B -pl ai-assistant-service -am -DskipTests package
FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 app
COPY --from=build /workspace/ai-assistant-service/target/ai-assistant-service-*.jar /app.jar
USER app
EXPOSE 8084
ENTRYPOINT ["java","-XX:MaxRAMPercentage=75","-jar","/app.jar"]
