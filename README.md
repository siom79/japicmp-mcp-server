# japicmp MCP Server

A [Model Context Protocol (MCP)](https://modelcontextprotocol.io/) server that exposes [japicmp](https://github.com/siom79/japicmp) as an AI tool. Connect it to Claude Desktop (or any MCP-compatible client) and ask your AI assistant to compare the APIs of any two Maven artifact versions — directly from Maven Central.

## What it does

The server provides two tools:

- **`compareJavaApi`** — downloads two JAR versions from Maven Central and compares their APIs
- **`compareLocalJars`** — compares two local JAR files on disk

Both run a full japicmp comparison and return a Markdown compatibility report with semver classification, a summary table, and detailed per-class breakdowns.

### Example

> "Compare `com.github.siom79.japicmp:japicmp` version 0.25.0 with 0.26.0 using japicmp"

```
Here are the results of comparing japicmp 0.25.0 → 0.26.0:

  ---
  Verdict: MAJOR (breaking changes)
  
  The release is not binary-compatible due to changes in japicmp.cmp.JApiCmpArchive.

  ---
  Breaking changes in JApiCmpArchive
  
  Three methods changed their return types to Optional<T>:

  ┌────────────┬─────────────────┬──────────────────┐
  │   Method   │ Old return type │ New return type  │
  ├────────────┼─────────────────┼──────────────────┤
  │ getBytes() │ byte[]          │ Optional         │
  ├────────────┼─────────────────┼──────────────────┤
  │ getFile()  │ File            │ Optional<File>   │
  ├────────────┼─────────────────┼──────────────────┤
  │ getName()  │ String          │ Optional<String> │
  └────────────┴─────────────────┴──────────────────┘

  These are binary and source incompatible — any code calling these methods needs to be updated to unwrap the Optional.

  ---
  Other modified classes (no compatibility changes)
  
  The following classes were modified but remain fully binary-, source-, and serialization-compatible:

  - japicmp.config.Options — field N_A modifier changed to public static final
  - japicmp.model.JApiBehavior
  - japicmp.model.JApiClass
  - japicmp.model.JApiField

  ---
  Summary: The only breaking change is the JApiCmpArchive return type wrapping in Optional. If you use that class directly, update call sites to handle Optional
  results.                                     |
```

The report identifies that `JApiCmpArchive.getFile()`, `getBytes()`, and `getName()` changed their return types to `Optional<T>` — a **binary-incompatible** change requiring a semver MAJOR bump.

## Prerequisites

- Java 25+

## Download

You can download the latest release [here](https://github.com/siom79/japicmp-mcp-server/releases).

## Build

### Prerequisites:

- Maven 3.9+

### Build command

```bash
mvn package
```

This produces `target/japicmp-mcp-server-0.0.5-SNAPSHOT.jar`.

## Integration with Claude

Add the server to your `.mcp.json`:

```json
{
  "mcpServers": {
    "japicmp": {
      "command": "java",
      "args": ["-jar", "/path/to/japicmp-mcp-server-0.0.5-SNAPSHOT.jar"]
    }
  }
}
```

Then restart your CLI. Both tools will be available automatically.

## Running as HTTP server

Besides stdio, the server can run as an HTTP server (MCP Streamable HTTP transport) so that it can be hosted
on a server and shared by several clients. Start it with the `http` profile:

```bash
java -jar japicmp-mcp-server-0.0.5-SNAPSHOT.jar --spring.profiles.active=http
```

The MCP endpoint is `http://<host>:8080/mcp`. Connect a client with:

```json
{
  "mcpServers": {
    "japicmp": {
      "type": "http",
      "url": "https://your-host/mcp"
    }
  }
}
```

### Docker

Each release is published as a Docker image (amd64 and arm64) to the
[GitHub Container Registry](https://github.com/siom79/japicmp-mcp-server/pkgs/container/japicmp-mcp-server):

```bash
docker run -p 8080:8080 -m 3g ghcr.io/siom79/japicmp-mcp-server:latest
```

The image starts the server in HTTP mode. The JVM uses 75% of the container's memory limit (`-m`) as heap,
without a limit 75% of the host's memory; see [Memory](#memory) for how much it needs.
Settings (see [Configuration](#configuration)) can be appended as arguments or passed with `-e`.

To build the image yourself:

```bash
mvn package
docker build -t japicmp-mcp-server .
docker run -p 8080:8080 -m 3g japicmp-mcp-server
```

In HTTP mode the tool `compareLocalJars` is disabled, because it would let every client read files of the
server. The server has no authentication of its own: put it behind a reverse proxy (e.g. nginx or Caddy)
that terminates TLS and authenticates the clients before you expose it to the internet.

### Caching

Downloaded JARs and generated reports are kept in in-memory [Caffeine](https://github.com/ben-manes/caffeine)
caches, nothing is written to disk. Released artifacts on Maven Central never change, so a repeated
comparison is answered from the cache, and a comparison of the same artifacts with other report filters
reuses the downloaded JARs. The caches are lost on restart.

### Limits

- **Parallel comparisons** (`japicmp.max-concurrent-comparisons`, default `2`): comparisons need a lot of CPU
  and memory, so only this many run at the same time, including the downloads. Further requests wait for a free
  slot and are rejected after `japicmp.comparison-queue-timeout` (default `60s`); requests served from the report
  cache do not wait.
- **Requests per minute** (`japicmp.rate-limit.requests-per-minute`, default `60`, `0` disables it): limit of
  MCP requests (HTTP POST) per client: per IPv4 address, and per /64 network for IPv6, because an IPv6 client
  usually has a whole /64 network to pick addresses from. Every MCP message counts, so connecting a client uses about
  three requests (`initialize`, `notifications/initialized`, `tools/list`) before the first tool call. Requests
  above the limit are rejected with HTTP 429 and a `Retry-After` header.

Behind a reverse proxy all requests come from the proxy's address. Let the proxy set `X-Forwarded-For` and
start the server with `--server.forward-headers-strategy=native`, so that the limit applies per client. Only
enable this if clients cannot reach the server directly, otherwise they can bypass the limit with a forged
header.

The rate limit only slows down single clients; it is no protection against many clients or a botnet. For a
server on the internet, authenticate the clients in the reverse proxy.

### Memory

The heap holds both caches (384 MB with the defaults) plus the running comparisons. A comparison holds both
JARs (up to 2 × `japicmp.download.max-jar-size`) and japicmp's model of their classes, which needs a multiple of
the JAR sizes. With the defaults, plan for a heap of about 2 GB (`-Xmx2g`, or `-m 3g` for the Docker image).
With less memory, lower `japicmp.download.max-jar-size`, `japicmp.max-concurrent-comparisons` or the cache sizes.

### Browser clients

Requests with an `Origin` header, i.e. from web pages, are rejected with HTTP 403 unless the origin is listed in
`japicmp.allowed-origins`. This protects against DNS rebinding attacks. Other MCP clients do not send this header
and are not affected.

### Configuration

All settings can be passed as command line arguments (e.g. `--japicmp.cache.jars-max-size=512MB`) or as
environment variables (e.g. `JAPICMP_CACHE_JARSMAXSIZE=512MB`).

| Property | Default | Description |
|----------|---------|-------------|
| `server.port` | `8080` | HTTP port (HTTP mode only) |
| `japicmp.local-jars.enabled` | `true` (`false` in HTTP mode) | Offer the `compareLocalJars` tool |
| `japicmp.maven-repository-url` | `https://repo1.maven.org/maven2/` | Maven repository the artifacts are downloaded from |
| `japicmp.max-concurrent-comparisons` | `2` | Number of comparisons running at the same time; further requests wait |
| `japicmp.comparison-queue-timeout` | `60s` | How long a request waits for a free comparison slot before it is rejected |
| `japicmp.allowed-origins` | (none) | Comma-separated origins of web pages that may access the server, e.g. `https://app.example.com` (HTTP mode only) |
| `japicmp.rate-limit.requests-per-minute` | `60` | MCP requests per minute and client (IPv4 address or IPv6 /64 network, HTTP mode only); `0` disables the limit |
| `japicmp.download.connect-timeout` | `10s` | Connect timeout for downloads |
| `japicmp.download.request-timeout` | `60s` | Timeout for a whole download |
| `japicmp.download.max-jar-size` | `100MB` | Larger artifacts are rejected |
| `japicmp.cache.jars-max-size` | `256MB` | Maximum total size of the cached JARs |
| `japicmp.cache.reports-max-size` | `128MB` | Maximum total size of the cached reports |
| `japicmp.cache.expire-after-access` | `24h` | Cache entries not used for this long are evicted |

Make sure the JVM has enough heap for both caches plus the comparisons, see [Memory](#memory).

## Tool reference

### `compareJavaApi`

Compares two Maven artifacts for API compatibility using japicmp. Returns a Markdown report.

| Parameter | Type | Description |
|-----------|------|-------------|
| `oldGroupId` | string | GroupId of the old artifact (e.g. `com.example`) |
| `oldArtifactId` | string | ArtifactId of the old artifact |
| `oldVersion` | string | Version of the old artifact (e.g. `1.0.0`) |
| `newGroupId` | string | GroupId of the new artifact |
| `newArtifactId` | string | ArtifactId of the new artifact |
| `newVersion` | string | Version of the new artifact |
| `onlyModified` | boolean | Only include modified API elements in the report |
| `onlyBinaryIncompatible` | boolean | Only include binary-incompatible changes in the report |

Both artifacts must be available on Maven Central.

### `compareLocalJars`

Compares two local JAR files for API compatibility using japicmp. Returns a Markdown report.

| Parameter | Type | Description |
|-----------|------|-------------|
| `oldJarPath` | string | Absolute path to the old JAR file |
| `newJarPath` | string | Absolute path to the new JAR file |
| `onlyModified` | boolean | Only include modified API elements in the report |
| `onlyBinaryIncompatible` | boolean | Only include binary-incompatible changes in the report |

Both paths must be absolute and point to readable `.jar` files.

### Example

> "Compare `/home/user/Downloads/japicmp-0.24.0.jar` with `/home/user/Downloads/japicmp-0.25.0.jar` using japicmp"

```
## Compatibility Report: japicmp 0.24.0 → 0.25.0

Verdict: MAJOR (breaking changes)

Breaking change in japicmp.compat.CompatibilityChanges:
  Removed: CompatibilityChanges(JarArchiveComparator)
  Added:   CompatibilityChanges(JarArchiveComparator, JarArchiveComparatorOptions)

New method in japicmp.util.FileHelper (compatible):
  Added: static public String guessVersion(File)
```

## Technology stack

| Component | Version |
|-----------|---------|
| Java | 25 |
| Spring Boot | 4.2.0 |
| Spring AI MCP Server | 2.1.0 |
| japicmp | 0.28.0 |
| Transport | stdio, Streamable HTTP |
| Cache | Caffeine (in-memory) |

## License

Same as the parent [japicmpweb](https://github.com/siom79/japicmp) project.
