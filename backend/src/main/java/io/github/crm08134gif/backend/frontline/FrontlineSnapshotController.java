package io.github.crm08134gif.backend.frontline;

import io.github.crm08134gif.backend.common.GzipJson;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/api/snapshots")
public class FrontlineSnapshotController {

    private static final int LINE_POINTS = 500;

    private final FrontlineSnapshotRepository repository;
    private final JsonMapper json;
    private final boolean cacheEnabled;

    // 메모리에 둔 응답. 적재기가 모두 끝난 뒤 한 번 채운다. 비어 있으면(null) DB에서 읽는다
    private volatile List<SnapshotResponse> cached;

    // 같은 목록을 미리 gzip한 바이트. gzip을 받는 클라이언트에게 그대로 준다
    private volatile byte[] cachedGzip;

    FrontlineSnapshotController(FrontlineSnapshotRepository repository,
                                JsonMapper json,
                                @Value("${public-data.cache}") boolean cacheEnabled){
        this.repository = repository;
        this.json = json;
        this.cacheEnabled = cacheEnabled;
    }

    // ApplicationReadyEvent는 적재기(ApplicationRunner)가 모두 끝난 다음에 온다
    @EventListener(ApplicationReadyEvent.class)
    void fillCache(){
        if (cacheEnabled) {
            cached = List.copyOf(repository.findAll(LINE_POINTS));
            cachedGzip = GzipJson.gzip(json, cached);
        }
    }

    @GetMapping
    ResponseEntity<?> list(@RequestHeader(value = HttpHeaders.ACCEPT_ENCODING, required = false) String acceptEncoding){
        byte[] gzipped = cachedGzip;
        if (gzipped != null && GzipJson.accepts(acceptEncoding)) {
            return GzipJson.response(gzipped);
        }
        List<SnapshotResponse> result = cached;
        if (result == null) {
            result = repository.findAll(LINE_POINTS);
        }
        return ResponseEntity.ok(result);
    }
}
