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

import java.util.List;
import java.util.Optional;
import java.util.concurrent.Semaphore;

@Service
public class ApiComparisonService {

    private final MavenRepositoryClient repositoryClient;
    private final Semaphore comparisonSlots;

    public ApiComparisonService(MavenRepositoryClient repositoryClient, JApiCmpProperties properties) {
        this.repositoryClient = repositoryClient;
        this.comparisonSlots = new Semaphore(properties.maxConcurrentComparisons(), true);
    }

    public record Jar(byte[] content, String name, String version) {
    }

    public record ReportFilter(boolean onlyModified, boolean onlyBinaryIncompatible) {
    }

    @Cacheable(cacheNames = CacheConfig.REPORTS, sync = true)
    public String compareMavenArtifacts(MavenArtifact oldArtifact, MavenArtifact newArtifact, ReportFilter filter) {
        Jar oldJar = new Jar(repositoryClient.downloadJar(oldArtifact), oldArtifact.toString(), oldArtifact.version());
        Jar newJar = new Jar(repositoryClient.downloadJar(newArtifact), newArtifact.toString(), newArtifact.version());
        return compare(oldJar, newJar, filter);
    }

    /**
     * Comparing large archives needs a lot of CPU and memory, so the number of comparisons running at the same
     * time is limited to keep a shared server responsive.
     */
    public String compare(Jar oldJar, Jar newJar, ReportFilter filter) {
        comparisonSlots.acquireUninterruptibly();
        try {
            return generateReport(oldJar, newJar, filter);
        } finally {
            comparisonSlots.release();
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
