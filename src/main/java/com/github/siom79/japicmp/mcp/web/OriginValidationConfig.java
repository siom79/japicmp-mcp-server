package com.github.siom79.japicmp.mcp.web;

import com.github.siom79.japicmp.mcp.config.JApiCmpProperties;
import io.modelcontextprotocol.server.transport.DefaultServerTransportSecurityValidator;
import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Rejects requests of web pages whose origin is not allowed. This prevents DNS rebinding attacks, where a web page
 * accesses an MCP server in the user's network. Requests without an Origin header (non-browser clients) may pass.
 */
@Configuration
@ConditionalOnWebApplication
public class OriginValidationConfig {

    @Bean
    McpServerCustomizer<WebMvcStreamableServerTransportProvider.Builder> originValidation(JApiCmpProperties properties) {
        return transport -> transport.securityValidator(DefaultServerTransportSecurityValidator.builder()
                .allowedOrigins(properties.allowedOrigins())
                .build());
    }
}
