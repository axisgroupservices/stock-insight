FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace

COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory=target/dependency

FROM eclipse-temurin:17-jre
WORKDIR /app

COPY --from=build /workspace/target/adk-agents-1.0-SNAPSHOT.jar /app/app.jar
COPY --from=build /workspace/target/dependency /app/lib

ENV PORT=8080
EXPOSE 8080

CMD ["sh", "-c", "java -cp '/app/app.jar:/app/lib/*' com.example.agent.api.SectorSnapshotApiServer \"$PORT\""]
