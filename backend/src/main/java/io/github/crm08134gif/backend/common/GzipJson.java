package io.github.crm08134gif.backend.common;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.zip.GZIPOutputStream;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.json.JsonMapper;

// 공개 자료 응답을 미리 한 번만 gzip해 두고 그대로 내보내는 도우미
public final class GzipJson {

    private GzipJson() {
    }

    // 목록을 JSON으로 바꾼 뒤 gzip한다. Spring이 HTTP 응답에 쓰는 JsonMapper를 받아 직렬화 설정을 똑같이 맞춘다
    public static byte[] gzip(JsonMapper json, Object value) {
        byte[] plain = json.writeValueAsBytes(value);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // try가 끝날 때 close()가 gzip 끝부분(트레일러)을 쓴다. 그래서 toByteArray()는 try 밖에서 부른다
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(plain);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    // 클라이언트가 gzip을 받을 수 있는지. 머리글이 없으면 못 받는 것으로 본다
    public static boolean accepts(String acceptEncoding) {
        return acceptEncoding != null && acceptEncoding.contains("gzip");
    }

    // Content-Encoding이 붙은 응답은 Caddy가 다시 압축하지 않고 그대로 넘긴다
    // Vary는 중간 캐시가 압축본과 평문을 섞어 주지 않게 한다
    public static ResponseEntity<byte[]> response(byte[] body) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_ENCODING, "gzip")
                .header(HttpHeaders.VARY, HttpHeaders.ACCEPT_ENCODING)
                .body(body);
    }
}
