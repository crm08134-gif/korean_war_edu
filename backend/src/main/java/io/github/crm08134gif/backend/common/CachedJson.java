package io.github.crm08134gif.backend.common;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.zip.GZIPOutputStream;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.json.JsonMapper;

// 바뀌지 않는 공개 자료 응답을 앱 시작 때 한 번만 만들어 두는 그릇
// - 평문 JSON과 gzip한 바이트를 둘 다 들고 있다 (실험 5: 요청마다 압축하지 않기)
// - 각각의 지문(ETag)도 미리 계산한다 (실험 6: 브라우저가 가진 것과 같으면 304로 본문 없이 답하기)
public final class CachedJson {

    private final byte[] plain;
    private final byte[] gzip;
    private final String plainEtag;
    private final String gzipEtag;

    private CachedJson(byte[] plain, byte[] gzip, String plainEtag, String gzipEtag) {
        this.plain = plain;
        this.gzip = gzip;
        this.plainEtag = plainEtag;
        this.gzipEtag = gzipEtag;
    }

    // 목록을 JSON으로 바꾸고, gzip하고, 지문을 계산한다. Spring이 HTTP 응답에 쓰는 JsonMapper를 받아 직렬화 설정을 똑같이 맞춘다
    public static CachedJson of(JsonMapper json, Object value) {
        byte[] plain = json.writeValueAsBytes(value);
        byte[] gzip = gzip(plain);
        // 지문은 실제로 보내는 바이트의 해시다. 평문과 gzip은 바이트가 다르니 지문도 저절로 달라진다(중간 캐시가 섞지 않게).
        // 내용이 같으면 서버가 여러 대여도, 다시 켜도 지문이 같다(Java의 gzip은 시각을 넣지 않아 같은 입력이면 같은 바이트).
        // "해시-gzip"처럼 꼬리를 붙이면 안 된다: Caddy encode가 요청의 If-None-Match에서 "-gzip"을 떼어 backend에 넘겨
        // 지문이 영원히 맞지 않는다(실험 6 첫 측정에서 304가 한 번도 안 나온 원인).
        return new CachedJson(plain, gzip, quotedHash(plain), quotedHash(gzip));
    }

    // 클라이언트가 gzip을 받으면 압축본을, 아니면 평문을 준다.
    // ETag를 붙여 두면 Spring이 요청의 If-None-Match와 비교해, 같을 때 본문 없이 304로 바꿔 보낸다
    public ResponseEntity<byte[]> response(String acceptEncoding) {
        boolean acceptsGzip = acceptEncoding != null && acceptEncoding.contains("gzip");
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                // no-cache = 저장은 하되 쓸 때마다 서버에 "바뀌었나?"를 묻는다(배포 직후에도 항상 최신)
                .cacheControl(CacheControl.noCache())
                // Accept-Encoding에 따라 본문이 달라진다고 알려 중간 캐시가 섞지 않게 한다
                .header(HttpHeaders.VARY, HttpHeaders.ACCEPT_ENCODING);
        if (acceptsGzip) {
            // Content-Encoding이 붙은 응답은 Caddy가 다시 압축하지 않고 그대로 넘긴다
            return builder.header(HttpHeaders.CONTENT_ENCODING, "gzip").eTag(gzipEtag).body(gzip);
        }
        return builder.eTag(plainEtag).body(plain);
    }

    private static byte[] gzip(byte[] plain) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // try가 끝날 때 close()가 gzip 끝부분(트레일러)을 쓴다. 그래서 toByteArray()는 try 밖에서 부른다
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(plain);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    // SHA-256의 앞 16글자(64비트)를 따옴표로 감싼 지문. 응답 몇 개를 구별하기에 충분하고 머리글이 짧다
    private static String quotedHash(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return "\"" + HexFormat.of().formatHex(digest).substring(0, 16) + "\"";
        } catch (NoSuchAlgorithmException e) {
            // 모든 자바 실행 환경에 SHA-256이 있으므로 일어나지 않는다
            throw new IllegalStateException(e);
        }
    }
}
