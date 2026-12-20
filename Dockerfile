# Build the jar first with: mvn package
FROM eclipse-temurin:25-jre

LABEL org.opencontainers.image.source="https://github.com/siom79/japicmp-mcp-server"
LABEL org.opencontainers.image.description="japicmp MCP server (Streamable HTTP)"

# The heap follows the container's memory limit (docker run -m 2g), see "Memory" in the README
ENV JDK_JAVA_OPTIONS="-XX:MaxRAMPercentage=75"

WORKDIR /app
COPY target/japicmp-mcp-server-*.jar /app/japicmp-mcp-server.jar

# unprivileged user, numeric because it does not exist in the base image
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/japicmp-mcp-server.jar", "--spring.profiles.active=http"]
