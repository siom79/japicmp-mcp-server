package com.github.siom79.japicmp.mcp.tools;

import com.github.siom79.japicmp.mcp.service.ApiComparisonService;
import com.github.siom79.japicmp.mcp.service.ApiComparisonService.Jar;
import com.github.siom79.japicmp.mcp.service.ApiComparisonService.ReportFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Reads files from the machine the server runs on. That is wanted for a local stdio server, but on a shared
 * HTTP server it would let every client read the server's files, so it can be switched off.
 */
@Service
@ConditionalOnProperty(name = "japicmp.local-jars.enabled", havingValue = "true", matchIfMissing = true)
public class LocalJarTools {

    private static final Logger log = LoggerFactory.getLogger(LocalJarTools.class);

    private final ApiComparisonService comparisonService;

    public LocalJarTools(ApiComparisonService comparisonService) {
        this.comparisonService = comparisonService;
    }

    @Tool(description = "Compares two local JAR files for API compatibility using japicmp. Returns a Markdown report.")
    public String compareLocalJars(
            @ToolParam(description = "Absolute path to the old JAR file") String oldJarPath,
            @ToolParam(description = "Absolute path to the new JAR file") String newJarPath,
            @ToolParam(description = "Only show modified API elements (default: false)") boolean onlyModified,
            @ToolParam(description = "Only show binary incompatible changes (default: false)") boolean onlyBinaryIncompatible) {

        Path oldPath = validateJar(oldJarPath);
        Path newPath = validateJar(newJarPath);
        log.info("Comparing local JARs: {} vs {}", oldPath, newPath);
        return comparisonService.compare(
                readJar(oldPath), readJar(newPath), new ReportFilter(onlyModified, onlyBinaryIncompatible));
    }

    private static Path validateJar(String path) {
        Path p = Path.of(path);
        if (!p.isAbsolute()) throw new IllegalArgumentException("Path must be absolute: " + path);
        if (!path.endsWith(".jar")) throw new IllegalArgumentException("File must have .jar extension: " + path);
        if (!Files.isReadable(p)) throw new IllegalArgumentException("File not readable: " + path);
        return p;
    }

    private static Jar readJar(Path path) {
        try {
            String fileName = path.getFileName().toString();
            return new Jar(Files.readAllBytes(path), fileName, fileName);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read JAR file: " + path, e);
        }
    }
}
