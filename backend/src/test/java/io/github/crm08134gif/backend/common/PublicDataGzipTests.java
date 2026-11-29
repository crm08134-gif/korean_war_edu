package io.github.crm08134gif.backend.common;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.crm08134gif.backend.TestcontainersConfiguration;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

// 운영처럼 공개 자료 캐시를 켰을 때: gzip을 받는 클라이언트에게는 미리 압축한 바이트를, 아니면 평문 JSON을 준다
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "public-data.cache=true")
@AutoConfigureMockMvc
class PublicDataGzipTests {

    @Autowired
    MockMvcTester mvc;

    @Test
    void gzipClientGetsPrecompressedBody() throws Exception {
        MvcTestResult result = mvc.get().uri("/api/snapshots").header("Accept-Encoding", "gzip").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).hasHeader("Content-Encoding", "gzip");
        assertThat(result).hasHeader("Vary", "Accept-Encoding");

        // 풀어 보면 평문 응답과 같은 JSON이어야 한다
        byte[] body = result.getResponse().getContentAsByteArray();
        String json;
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(body))) {
            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertThat(json).startsWith("[").contains("\"snapshotDate\":\"1950-06-25\"");
    }

    @Test
    void plainClientGetsJson() {
        MvcTestResult result = mvc.get().uri("/api/snapshots").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).doesNotContainHeader("Content-Encoding");
        assertThat(result).bodyJson().extractingPath("$[0].title").isEqualTo("개전");
    }
}
