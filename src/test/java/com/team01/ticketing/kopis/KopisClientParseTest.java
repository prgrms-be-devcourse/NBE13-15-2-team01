package com.team01.ticketing.kopis;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KopisClientParseTest {

    private final KopisClient client = new KopisClient(new KopisProperties("test-key", null));

    private byte[] bytes(String xml) {
        return xml.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void parsesPerformancesFromXml() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <dbs>
                  <db>
                    <mt20id>PF132236</mt20id>
                    <prfnm>뮤지컬 테스트</prfnm>
                    <prfpdfrom>2026.12.01</prfpdfrom>
                    <prfpdto>2026.12.31</prfpdto>
                    <fcltynm>샤롯데씨어터</fcltynm>
                    <poster>http://www.kopis.or.kr/upload/pfmPoster/test.gif</poster>
                    <genrenm>뮤지컬</genrenm>
                    <prfstate>공연예정</prfstate>
                  </db>
                  <db>
                    <mt20id>PF200001</mt20id>
                    <prfnm>연극 테스트</prfnm>
                    <prfpdfrom>2026.12.05</prfpdfrom>
                    <prfpdto>2026.12.06</prfpdto>
                    <fcltynm>대학로 소극장</fcltynm>
                    <poster>http://www.kopis.or.kr/upload/pfmPoster/test2.gif</poster>
                    <genrenm>연극</genrenm>
                  </db>
                </dbs>
                """;

        List<KopisPerformanceItem> items = client.parse(bytes(xml));

        assertThat(items).hasSize(2);
        KopisPerformanceItem first = items.get(0);
        assertThat(first.kopisId()).isEqualTo("PF132236");
        assertThat(first.title()).isEqualTo("뮤지컬 테스트");
        assertThat(first.genre()).isEqualTo("뮤지컬");
        assertThat(first.venueName()).isEqualTo("샤롯데씨어터");
        assertThat(first.posterUrl()).isEqualTo("http://www.kopis.or.kr/upload/pfmPoster/test.gif");
        assertThat(first.startDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(first.endDate()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(items.get(1).kopisId()).isEqualTo("PF200001");
    }

    @Test
    void skipsItemsMissingIdOrTitle() {
        String xml = """
                <dbs>
                  <db><prfnm>아이디 없음</prfnm></db>
                  <db><mt20id>PF000001</mt20id></db>
                  <db><mt20id>PF000002</mt20id><prfnm>정상</prfnm></db>
                </dbs>
                """;

        List<KopisPerformanceItem> items = client.parse(bytes(xml));

        assertThat(items).extracting(KopisPerformanceItem::kopisId).containsExactly("PF000002");
    }

    @Test
    void setsNullForInvalidOrBlankDatesAndOptionalFields() {
        String xml = """
                <dbs>
                  <db>
                    <mt20id>PF000003</mt20id>
                    <prfnm>날짜 이상</prfnm>
                    <prfpdfrom>2026-12-01</prfpdfrom>
                    <prfpdto>  </prfpdto>
                  </db>
                </dbs>
                """;

        List<KopisPerformanceItem> items = client.parse(bytes(xml));

        assertThat(items).hasSize(1);
        KopisPerformanceItem item = items.get(0);
        assertThat(item.startDate()).isNull();
        assertThat(item.endDate()).isNull();
        assertThat(item.genre()).isNull();
        assertThat(item.posterUrl()).isNull();
        assertThat(item.venueName()).isNull();
    }

    @Test
    void returnsEmptyListWhenNoDbElements() {
        List<KopisPerformanceItem> items = client.parse(bytes("<dbs></dbs>"));

        assertThat(items).isEmpty();
    }

    @Test
    void trimsWhitespaceAroundValues() {
        String xml = """
                <dbs>
                  <db>
                    <mt20id>  PF000004  </mt20id>
                    <prfnm>
                      공백 테스트
                    </prfnm>
                  </db>
                </dbs>
                """;

        List<KopisPerformanceItem> items = client.parse(bytes(xml));

        assertThat(items.get(0).kopisId()).isEqualTo("PF000004");
        assertThat(items.get(0).title()).isEqualTo("공백 테스트");
    }

    @Test
    void throwsKopisApiFailedOnMalformedXml() {
        assertThatThrownBy(() -> client.parse(bytes("<dbs><db>")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.KOPIS_API_FAILED);
    }

    @Test
    void rejectsDoctypeToBlockXxe() {
        String xml = """
                <?xml version="1.0"?>
                <!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <dbs><db><mt20id>PF000005</mt20id><prfnm>&xxe;</prfnm></db></dbs>
                """;

        assertThatThrownBy(() -> client.parse(bytes(xml)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.KOPIS_API_FAILED);
    }
}