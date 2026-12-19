package com.github.siom79.japicmp.mcp.service;

import java.util.regex.Pattern;

public record MavenArtifact(String groupId, String artifactId, String version) {

    private static final Pattern COORDINATE = Pattern.compile("[A-Za-z0-9_.-]+");

    public MavenArtifact {
        requireValidCoordinate("groupId", groupId);
        requireValidCoordinate("artifactId", artifactId);
        requireValidCoordinate("version", version);
    }

    /**
     * The coordinates become segments of the download URL, so anything that could leave the artifact's
     * directory in the repository ("/", "..") is rejected.
     */
    private static void requireValidCoordinate(String name, String value) {
        if (value == null || !COORDINATE.matcher(value).matches() || value.contains("..")) {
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
