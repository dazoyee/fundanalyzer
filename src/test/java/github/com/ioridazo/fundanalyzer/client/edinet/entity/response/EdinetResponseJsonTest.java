package github.com.ioridazo.fundanalyzer.client.edinet.entity.response;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EdinetResponseJsonTest {

    @Test
    @DisplayName("EDINET 応答の JSON キー（docID・JCN・parentDocID を含む）が record に入り、未知のキーは無視される")
    void deserialize() {
        final var json = """
                {"metadata":{"title":"t","parameter":{"date":"2019-04-01","type":"2","x":1},
                 "resultset":{"count":"1"},"processDateTime":"p","status":"200","message":"OK","unknown":1},
                 "results":[{"seqNumber":"1","docID":"S1","edinetCode":"E1","secCode":"10000","JCN":"123",
                 "filerName":"f","docTypeCode":"120","periodEnd":"2020-12-31","parentDocID":"P1","extra":"v"}]}
                """;
        final var actual = JsonMapper.builder().build().readValue(json, EdinetResponse.class);

        assertEquals("t", actual.metadata().title());
        assertEquals("2019-04-01", actual.metadata().parameter().date());
        assertEquals("2", actual.metadata().parameter().type());
        assertEquals("1", actual.metadata().resultset().count());
        assertEquals("OK", actual.metadata().message());
        final var r = actual.results().get(0);
        assertEquals("S1", r.docId());
        assertEquals("123", r.jcn());
        assertEquals("P1", r.getParentDocID().orElseThrow());
        assertEquals("E1", r.getEdinetCode().orElseThrow());
        assertTrue(r.getDocTypeCode().isPresent());
        assertEquals("2020-12-31", r.getPeriodEnd().orElseThrow());
    }
}
