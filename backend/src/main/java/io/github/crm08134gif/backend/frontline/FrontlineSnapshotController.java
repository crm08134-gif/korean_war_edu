package io.github.crm08134gif.backend.frontline;

import io.github.crm08134gif.backend.common.CachedJson;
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

    // 메모리에 둔 응답(평문·gzip 바이트와 지문). 적재기가 모두 끝난 뒤 한 번 채운다. 비어 있으면(null) DB에서 읽는다
    private volatile CachedJson cached;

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
            cached = CachedJson.of(json, repository.findAll(LINE_POINTS));
        }
    }

    @GetMapping
    ResponseEntity<?> list(@RequestHeader(value = HttpHeaders.ACCEPT_ENCODING, required = false) String acceptEncoding){
        CachedJson result = cached;
        if (result != null) {
            return result.response(acceptEncoding);
        }
        return ResponseEntity.ok(repository.findAll(LINE_POINTS));
    }
}
