package com.github.siom79.japicmp.mcp.service;

import com.github.siom79.japicmp.mcp.config.JApiCmpProperties;
import com.github.siom79.japicmp.mcp.service.ApiComparisonService.ReportFilter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.util.unit.DataSize;

import java.net.URI;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ApiComparisonServiceTest {

    private static final MavenArtifact OLD = new MavenArtifact("g", "a", "1");
    private static final MavenArtifact NEW = new MavenArtifact("g", "a", "2");
    private static final ReportFilter FILTER = new ReportFilter(false, false);

    private final CountDownLatch downloadStarted = new CountDownLatch(1);
    private final CountDownLatch finishDownload = new CountDownLatch(1);
    private final AtomicInteger downloads = new AtomicInteger();

    @Test
    void rejectsRequestWithoutDownloadingWhenNoSlotGetsFree() throws Exception {
        JApiCmpProperties properties = new JApiCmpProperties(
                URI.create("http://localhost/"), 1, Duration.ofMillis(100), null, null,
                new JApiCmpProperties.Download(Duration.ofSeconds(1), Duration.ofSeconds(1), DataSize.ofBytes(1)), null);
        ApiComparisonService service = new ApiComparisonService(new BlockingRepositoryClient(properties), properties);

        var running = CompletableFuture.runAsync(() -> service.compareMavenArtifacts(OLD, NEW, FILTER));
        downloadStarted.await();

        assertThatThrownBy(() -> service.compareMavenArtifacts(OLD, NEW, FILTER)).hasMessageContaining("busy");
        assertThat(downloads).hasValue(1);

        finishDownload.countDown();
        assertThatThrownBy(running::join).hasRootCauseMessage("download failed");
        // the failed comparison has released its slot
        assertThatThrownBy(() -> service.compareMavenArtifacts(OLD, NEW, FILTER)).hasMessage("download failed");
    }

    private class BlockingRepositoryClient extends MavenRepositoryClient {

        BlockingRepositoryClient(JApiCmpProperties properties) {
            super(properties);
        }

        @Override
        public byte[] downloadJar(MavenArtifact artifact) {
            downloads.incrementAndGet();
            downloadStarted.countDown();
            try {
                finishDownload.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("download failed");
        }
    }
}
