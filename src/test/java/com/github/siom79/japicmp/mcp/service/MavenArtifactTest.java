package com.github.siom79.japicmp.mcp.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class MavenArtifactTest {

    @Test
    void acceptsVersionWithBuildMetadata() {
        assertThat(new MavenArtifact("org.openjfx", "javafx-base", "11-ea+25").jarPath())
                .isEqualTo("org/openjfx/javafx-base/11-ea+25/javafx-base-11-ea+25.jar");
    }

    @Test
    void rejectsPathSegmentsInVersion() {
        assertThatIllegalArgumentException().isThrownBy(() -> new MavenArtifact("g", "a", "1/2"));
        assertThatIllegalArgumentException().isThrownBy(() -> new MavenArtifact("g", "a", ".."));
    }
}
