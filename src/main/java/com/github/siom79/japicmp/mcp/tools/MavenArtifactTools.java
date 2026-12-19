package com.github.siom79.japicmp.mcp.tools;

import com.github.siom79.japicmp.mcp.service.ApiComparisonService;
import com.github.siom79.japicmp.mcp.service.ApiComparisonService.ReportFilter;
import com.github.siom79.japicmp.mcp.service.MavenArtifact;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

@Service
public class MavenArtifactTools {

    private static final Logger log = LoggerFactory.getLogger(MavenArtifactTools.class);

    private final ApiComparisonService comparisonService;

    public MavenArtifactTools(ApiComparisonService comparisonService) {
        this.comparisonService = comparisonService;
    }

    @Tool(description = "Compares two Maven artifacts for API compatibility using japicmp. Returns a Markdown report.")
    public String compareJavaApi(
            @ToolParam(description = "GroupId of the old artifact (e.g. com.example)") String oldGroupId,
            @ToolParam(description = "ArtifactId of the old artifact") String oldArtifactId,
            @ToolParam(description = "Version of the old artifact (e.g. 1.0.0)") String oldVersion,
            @ToolParam(description = "GroupId of the new artifact") String newGroupId,
            @ToolParam(description = "ArtifactId of the new artifact") String newArtifactId,
            @ToolParam(description = "Version of the new artifact") String newVersion,
            @ToolParam(description = "Only show modified API elements (default: false)") boolean onlyModified,
            @ToolParam(description = "Only show binary incompatible changes (default: false)") boolean onlyBinaryIncompatible) {

        MavenArtifact oldArtifact = new MavenArtifact(oldGroupId, oldArtifactId, oldVersion);
        MavenArtifact newArtifact = new MavenArtifact(newGroupId, newArtifactId, newVersion);
        log.info("Comparing {} vs {}", oldArtifact, newArtifact);
        return comparisonService.compareMavenArtifacts(
                oldArtifact, newArtifact, new ReportFilter(onlyModified, onlyBinaryIncompatible));
    }
}
