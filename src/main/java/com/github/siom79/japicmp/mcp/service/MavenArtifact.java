package com.github.siom79.japicmp.mcp.service;

import java.util.regex.Pattern;

public record MavenArtifact(String groupId, String artifactId, String version) {

    /**
     * Dot-separated names without empty segments. A groupId like "." or ".x" would otherwise become a path
     * starting with "/" or "//" and redirect the download to another path or host.
     */
    private static final Pattern COORDINATE = Pattern.compile("[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*");
    // versions may contain build metadata, e.g. 11-ea+25
    private static final Pattern VERSION = Pattern.compile("[A-Za-z0-9_+-]+(\\.[A-Za-z0-9_+-]+)*");

    public MavenArtifact {
        requireValidCoordinate("groupId", groupId, COORDINATE);
        requireValidCoordinate("artifactId", artifactId, COORDINATE);
        requireValidCoordinate("version", version, VERSION);
    }

    /**
     * The coordinates become segments of the download URL, so anything that could leave the artifact's
     * directory in the repository ("/", "..", empty segments) is rejected.
     */
    private static void requireValidCoordinate(String name, String value, Pattern allowed) {
        if (value == null || !allowed.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid " + name + ": '" + value + "'");
        }
    }

    public String jarPath() {
        return groupId.replace('.', '/') + "/" + artifactId + "/" + version + "/" + artifactId + "-" + version + ".jar";
    }

    @Override
    public String toString() {
        return groupId + ":" + artifactId + ":" + version;
    }
}
