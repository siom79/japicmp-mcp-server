package com.github.siom79.japicmp.mcp.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class MavenArtifactTest {

    @Test
    void acceptsVersionWithBuildMetadata() {
        assertThat(new MavenArtifact("org.openjfx", "javafx-base", "11-ea+25").jarPath())
                .isEqualTo("org/openjfx/javafx-base/11-ea+25/javafx-base-11-ea+25.jar");
    }

    @Test
    void acceptsArtifactIdWithDots() {
        assertThat(new MavenArtifact("jakarta.xml.bind", "jakarta.xml.bind-api", "2.3.3").jarPath())
                .isEqualTo("jakarta/xml/bind/jakarta.xml.bind-api/2.3.3/jakarta.xml.bind-api-2.3.3.jar");
    }

    @Test
    void rejectsPathSegmentsInVersion() {
        assertThatIllegalArgumentException().isThrownBy(() -> new MavenArtifact("g", "a", "1/2"));
        assertThatIllegalArgumentException().isThrownBy(() -> new MavenArtifact("g", "a", ".."));
    }

    @ParameterizedTest
    @ValueSource(strings = {".", ".x", "x.", "x..y", "", "x/y"})
    void rejectsGroupIdWithEmptySegments(String groupId) {
        assertThatIllegalArgumentException().isThrownBy(() -> new MavenArtifact(groupId, "a", "1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {".", ".a", "a.", ""})
    void rejectsArtifactIdOrVersionWithEmptySegments(String value) {
        assertThatIllegalArgumentException().isThrownBy(() -> new MavenArtifact("g", value, "1"));
        assertThatIllegalArgumentException().isThrownBy(() -> new MavenArtifact("g", "a", value));
    }
}
