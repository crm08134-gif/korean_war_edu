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
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

// 운영처럼 공개 자료 캐시를 켰을 때
// - gzip을 받는 클라이언트에게는 미리 압축한 바이트를, 아니면 평문 JSON을 준다 (실험 5)
// - 응답마다 지문(ETag)과 Cache-Control: no-cache를 붙이고, 브라우저가 같은 지문을 보내면 304로 본문 없이 답한다 (실험 6)
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "public-data.cache=true")
@AutoConfigureMockMvc
class PublicDataCacheTests {

    @Autowired
    MockMvcTester mvc;

    @Test
    void gzipClientGetsPrecompressedBodyWithEtag() throws Exception {
        MvcTestResult result = mvc.get().uri("/api/snapshots").header("Accept-Encoding", "gzip").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).hasHeader("Content-Encoding", "gzip");
        assertThat(result).hasHeader("Vary", "Accept-Encoding");
        // Spring Security 기본값(no-store)이 아니라 우리가 정한 no-cache여야 브라우저가 저장한다
        assertThat(result).hasHeader("Cache-Control", "no-cache");
        // 지문에 "-gzip" 꼬리를 붙이지 않는다. Caddy가 요청의 If-None-Match에서 그 꼬리를 떼어 지문이 맞지 않게 된다
        assertThat(result.getResponse().getHeader("ETag")).startsWith("\"").doesNotContain("-gzip");

        // 풀어 보면 평문 응답과 같은 JSON이어야 한다
        byte[] body = result.getResponse().getContentAsByteArray();
        String json;
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(body))) {
            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertThat(json).startsWith("[").contains("\"snapshotDate\":\"1950-06-25\"");
    }

    @Test
    void plainClientGetsJsonWithDifferentEtag() {
        MvcTestResult plain = mvc.get().uri("/api/snapshots").exchange();
        MvcTestResult gzip = mvc.get().uri("/api/snapshots").header("Accept-Encoding", "gzip").exchange();

        assertThat(plain).hasStatusOk();
        assertThat(plain).doesNotContainHeader("Content-Encoding");
        assertThat(plain).bodyJson().extractingPath("$[0].title").isEqualTo("개전");
        // 바이트가 다른 두 응답은 지문도 달라야 한다
        assertThat(plain.getResponse().getHeader("ETag")).isNotEqualTo(gzip.getResponse().getHeader("ETag"));
    }

    @Test
    void sameEtagGetsNotModifiedWithoutBody() {
        MvcTestResult first = mvc.get().uri("/api/events").header("Accept-Encoding", "gzip").exchange();
        String etag = first.getResponse().getHeader("ETag");

        MvcTestResult again = mvc.get().uri("/api/events")
                .header("Accept-Encoding", "gzip")
                .header("If-None-Match", etag)
                .exchange();

        assertThat(again).hasStatus(HttpStatus.NOT_MODIFIED);
        assertThat(again.getResponse().getContentAsByteArray()).isEmpty();
        assertThat(again).hasHeader("ETag", etag);
    }

    @Test
    void differentEtagGetsFullBody() {
        MvcTestResult result = mvc.get().uri("/api/stories")
                .header("Accept-Encoding", "gzip")
                .header("If-None-Match", "\"0000000000000000\"")
                .exchange();

        assertThat(result).hasStatusOk();
        assertThat(result.getResponse().getContentAsByteArray()).isNotEmpty();
    }
}
