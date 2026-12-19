package com.github.siom79.japicmp.mcp.config;

import com.github.siom79.japicmp.mcp.tools.LocalJarTools;
import com.github.siom79.japicmp.mcp.tools.MavenArtifactTools;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

@Configuration
@EnableConfigurationProperties(JApiCmpProperties.class)
public class JApiCmpMcpConfig {

    @Bean
    ToolCallbackProvider japicmpTools(MavenArtifactTools mavenArtifactTools, ObjectProvider<LocalJarTools> localJarTools) {
        List<Object> tools = new ArrayList<>();
        tools.add(mavenArtifactTools);
        localJarTools.ifAvailable(tools::add);
        return MethodToolCallbackProvider.builder().toolObjects(tools.toArray()).build();
    }
}
