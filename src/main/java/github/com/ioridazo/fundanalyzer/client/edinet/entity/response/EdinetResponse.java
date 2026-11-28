package github.com.ioridazo.fundanalyzer.client.edinet.entity.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record EdinetResponse(
        //メタデータ
        @JsonProperty("metadata") Metadata metadata,
        // 提出書類一覧
        @JsonProperty("results") List<Results> results
) {
}
