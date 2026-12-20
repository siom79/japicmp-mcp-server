package com.github.siom79.japicmp.mcp.service;

import com.github.siom79.japicmp.mcp.config.CacheConfig;
import com.github.siom79.japicmp.mcp.config.JApiCmpProperties;
import japicmp.cmp.JApiCmpArchive;
import japicmp.cmp.JarArchiveComparator;
import japicmp.cmp.JarArchiveComparatorOptions;
import japicmp.config.Options;
import japicmp.model.JApiClass;
import japicmp.output.markdown.MarkdownOutputGenerator;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Service
public class ApiComparisonService {

    private final MavenRepositoryClient repositoryClient;
    private final Semaphore comparisonSlots;
    private final Duration queueTimeout;

    public ApiComparisonService(MavenRepositoryClient repositoryClient, JApiCmpProperties properties) {
        this.repositoryClient = repositoryClient;
        this.comparisonSlots = new Semaphore(properties.maxConcurrentComparisons(), true);
        this.queueTimeout = properties.comparisonQueueTimeout();
    }

    public record Jar(byte[] content, String name, String version) {
    }

    public record ReportFilter(boolean onlyModified, boolean onlyBinaryIncompatible) {
    }

    @Cacheable(cacheNames = CacheConfig.REPORTS, sync = true)
    public String compareMavenArtifacts(MavenArtifact oldArtifact, MavenArtifact newArtifact, ReportFilter filter) {
        // download within the slot, so that waiting requests do not hold JARs in memory
        return inComparisonSlot(() -> generateReport(download(oldArtifact), download(newArtifact), filter));
    }

    public String compare(Jar oldJar, Jar newJar, ReportFilter filter) {
        return inComparisonSlot(() -> generateReport(oldJar, newJar, filter));
    }

    private Jar download(MavenArtifact artifact) {
        return new Jar(repositoryClient.downloadJar(artifact), artifact.toString(), artifact.version());
    }

    /**
     * Comparing large archives needs a lot of CPU and memory, so the number of comparisons running at the same
     * time is limited to keep a shared server responsive. Requests that do not get a slot in time are rejected.
     */
    private String inComparisonSlot(Supplier<String> comparison) {
        acquireSlot();
        try {
            return comparison.get();
        } finally {
            comparisonSlots.release();
        }
    }

    private void acquireSlot() {
        try {
            if (!comparisonSlots.tryAcquire(queueTimeout.toNanos(), TimeUnit.NANOSECONDS)) {
                throw new IllegalStateException("The server is busy with other comparisons, please try again later");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for other comparisons", e);
        }
    }

    private static String generateReport(Jar oldJar, Jar newJar, ReportFilter filter) {
        List<JApiCmpArchive> oldArchives = List.of(toArchive(oldJar));
        List<JApiCmpArchive> newArchives = List.of(toArchive(newJar));

        JarArchiveComparatorOptions comparatorOptions = new JarArchiveComparatorOptions();
        comparatorOptions.getIgnoreMissingClasses().setIgnoreAllMissingClasses(true);
        List<JApiClass> jApiClasses = new JarArchiveComparator(comparatorOptions).compare(oldArchives, newArchives);

        Options options = Options.newDefault();
        options.setHtmlOutputFile(Optional.of(""));
        options.setOldArchives(oldArchives);
        options.setNewArchives(newArchives);
        options.setOutputOnlyModifications(filter.onlyModified());
        options.setOutputOnlyBinaryIncompatibleModifications(filter.onlyBinaryIncompatible());
        return new MarkdownOutputGenerator(options, jApiClasses).generate();
    }

    private static JApiCmpArchive toArchive(Jar jar) {
        return new JApiCmpArchive(jar.content(), jar.version(), jar.name());
    }
}
