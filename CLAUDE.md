# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

MCP server that exposes [japicmp](https://github.com/siom79/japicmp) as two tools: `compareJavaApi` (downloads two artifacts from a Maven repository) and `compareLocalJars` (two JARs on disk). Both return a Markdown compatibility report. Spring Boot with Spring AI's MCP server starter.

## Commands

Requires Java 25 and Maven 3.9+ (no Maven wrapper). No linter is configured; CI runs `mvn -B package`.

```bash
mvn package                                        # build the executable jar and run all tests
mvn test -Dtest=HttpServerTest                     # one test class
mvn test -Dtest=HttpServerTest#reportsMissingArtifact   # one test method

java -jar target/japicmp-mcp-server-*.jar                                  # stdio mode
java -jar target/japicmp-mcp-server-*.jar --spring.profiles.active=http    # HTTP mode, http://localhost:8080/mcp
```

Run tests through Maven: `maven-dependency-plugin` copies two japicmp releases to `target/test-jars`, and surefire passes their paths and versions as `japicmp.test.*` system properties. Started directly from an IDE, the integration tests lack both.

The repo's `.mcp.json` runs the jar from `target/`, so the `japicmp` MCP tools in a Claude Code session reflect the last `mvn package`, not the current sources.

## Architecture

**One application, two modes.** `application.yaml` configures the default stdio mode (no web server); the `http` profile (`application-http.yaml`) switches to a servlet server with the Streamable HTTP transport. Mode-specific beans are conditional:

- `LocalJarTools` depends on `japicmp.local-jars.enabled`, which is off in HTTP mode because the tool would let every client read the server's files.
- `RateLimitFilter` exists only in a web application. It counts POSTs per client (`ClientKey`: IPv4 address, IPv6 /64 network); every MCP message counts, not just tool calls.
- `OriginValidationConfig` exists only in a web application. It rejects requests with an `Origin` header that is not in `japicmp.allowed-origins` (DNS rebinding protection); requests without the header pass.

**In stdio mode stdout is the protocol channel.** Anything else written there corrupts it, which is why the banner is off and `logback-spring.xml` logs to stderr and `/tmp/japicmp-mcp.log`.

**Request flow:** `tools/*` (the `@Tool` methods) → `ApiComparisonService` → `MavenRepositoryClient` for downloads → japicmp's `JarArchiveComparator` and `MarkdownOutputGenerator`. JARs are handled as `byte[]` in memory and never written to disk.

- A new tool class must be added to the `ToolCallbackProvider` in `JApiCmpMcpConfig`; annotating methods with `@Tool` is not enough.
- There are two Caffeine caches (`CacheConfig`): `jars`, bounded by total bytes, and `reports`, also bounded by size and keyed by both artifacts and the filter. They rely on `@Cacheable(sync = true)` proxies, so calls from within the same class bypass them. Caching assumes released artifacts are immutable. The caches are Caffeine `AsyncCache`s that load on virtual threads: a synchronous Caffeine cache would block other keys in the same hash bin during a load that can take minutes.
- `compareLocalJars` calls `ApiComparisonService.compare` directly and is not cached. The semaphore in `inComparisonSlot` limits parallel comparisons for both tools; report cache hits do not take a slot. `compareJavaApi` also downloads within the slot, so that waiting requests do not hold JARs in memory.
- `MavenArtifact` validates coordinates because they become segments of the download URL: no empty segments, so a groupId like `.` cannot produce a path starting with `//`. `MavenRepositoryClient` appends the path to the repository URL instead of using `URI.resolve`, which would read `//host/...` as another host. Keep both when changing how URLs are built.

**Settings** are bound to the `JApiCmpProperties` record, with defaults only in `application.yaml`. A new setting needs both, plus a row in the README's configuration table.

## Code style

Follow Clean Code: small methods with one purpose and names that reveal intent.

Do not write comments that explain what the code does; rename or extract a method instead. Comments are only for what the code cannot express, such as the reason for a decision, a constraint or a security consideration (see `LocalJarTools` and `MavenArtifact` for examples).

## Tests

The integration tests start the real application and talk to it over MCP or HTTP:

- `CompareJapicmpVersionsTest`: stdio mode as a subprocess; `compareJavaApi` needs access to Maven Central.
- `HttpServerTest`: HTTP mode against a local fake Maven repository that counts downloads, to verify the caches.
- `RateLimitTest`: HTTP mode with a low request limit.
- `OriginValidationTest`: HTTP mode with one allowed origin.

## Release

Releases are made with the manually triggered `release.yml` workflow. Afterwards it replaces the old version string with the next snapshot version in all files of the repository (README, `.mcp.json`, ...), so do not bump versions by hand.
