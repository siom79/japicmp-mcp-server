# Build the jar first with: mvn package
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/japicmp-mcp-server-*.jar /app/japicmp-mcp-server.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/japicmp-mcp-server.jar", "--spring.profiles.active=http"]
