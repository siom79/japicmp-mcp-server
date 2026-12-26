# Build the jar first with: mvn package
FROM eclipse-temurin:25-jre

LABEL org.opencontainers.image.source="https://github.com/siom79/japicmp-mcp-server"
LABEL org.opencontainers.image.description="japicmp MCP server (Streamable HTTP)"

# Heap for the JAR cache plus the comparisons, override with: docker run -e JDK_JAVA_OPTIONS=-Xmx2g
ENV JDK_JAVA_OPTIONS="-Xmx1g"

WORKDIR /app
COPY target/japicmp-mcp-server-*.jar /app/japicmp-mcp-server.jar

# unprivileged user, numeric because it does not exist in the base image
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/japicmp-mcp-server.jar", "--spring.profiles.active=http"]
