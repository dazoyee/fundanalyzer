package github.com.ioridazo.fundanalyzer.domain.interactor;

import github.com.ioridazo.fundanalyzer.client.csv.CsvCommander;
import github.com.ioridazo.fundanalyzer.client.file.FileOperator;
import github.com.ioridazo.fundanalyzer.client.jsoup.JsoupClient;
import github.com.ioridazo.fundanalyzer.client.edinet.EdinetCodeListClient;
import github.com.ioridazo.fundanalyzer.domain.domain.specification.CompanySpecification;
import github.com.ioridazo.fundanalyzer.domain.domain.specification.IndustrySpecification;
import github.com.ioridazo.fundanalyzer.domain.value.Company;
import github.com.ioridazo.fundanalyzer.domain.value.ListingStatus;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerCircuitBreakerRecordException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerRateLimiterException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerScrapingException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerShortCircuitException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerNotExistException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerFileException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerRestClientException;
import github.com.ioridazo.fundanalyzer.web.model.CodeInputData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.mockito.Mockito;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompanyInteractorTest {

    private CompanySpecification companySpecification;
    private FileOperator fileOperator;
    private EdinetCodeListClient edinetCodeListClient;
    private JsoupClient jsoupClient;

    private CompanyInteractor companyInteractor;

    @BeforeEach
    void setUp() {
        companySpecification = Mockito.mock(CompanySpecification.class);
        fileOperator = Mockito.mock(FileOperator.class);
        edinetCodeListClient = Mockito.mock(EdinetCodeListClient.class);
        jsoupClient = Mockito.mock(JsoupClient.class);

        companyInteractor = Mockito.spy(new CompanyInteractor(
                Mockito.mock(IndustrySpecification.class),
                companySpecification,
                fileOperator,
                Mockito.mock(CsvCommander.class),
                edinetCodeListClient,
                jsoupClient
        ));
        companyInteractor.pathCompany = "pathCompany";
        companyInteractor.pathCompanyZip = "pathCompanyZip";
    }

    @Nested
    class getUpdateDate {

        @DisplayName("getUpdateDate : 企業情報の更新日時を取得する")
        @Test
        void present() {
            when(companySpecification.findLastUpdateDateTime()).thenReturn(Optional.of("time"));

            assertEquals("time", companyInteractor.getUpdateDate());
        }

        @DisplayName("getUpdateDate : 更新日時がないときはnullとなる")
        @Test
        void empty() {
            when(companySpecification.findLastUpdateDateTime()).thenReturn(Optional.empty());

            assertEquals("null", companyInteractor.getUpdateDate());
        }
    }

    @Nested
    class importCompanyInfo {

        @DisplayName("importCompanyInfo : 企業情報ファイルを取得して登録する")
        @Test
        void ok() throws IOException {
            when(edinetCodeListClient.download(any())).thenReturn("fileName");
            doNothing().when(companyInteractor).saveCompanyInfo();

            assertDoesNotThrow(() -> companyInteractor.importCompanyInfo());
            verify(edinetCodeListClient, times(1)).download(any());
            verify(fileOperator, times(1)).decodeZipFile(any(), any());
            verify(companyInteractor, times(1)).saveCompanyInfo();
        }

        @DisplayName("importCompanyInfo : EDINETコードリスト取得中にエラーが発生したときの挙動を確認する")
        @Test
        void fundanalyzerRestClientException() {
            when(edinetCodeListClient.download(any())).thenThrow(FundanalyzerRestClientException.class);
            doNothing().when(companyInteractor).saveCompanyInfo();

            assertDoesNotThrow(() -> companyInteractor.importCompanyInfo());
            verify(edinetCodeListClient, times(1)).download(any());
            verify(companyInteractor, times(1)).saveCompanyInfo();
        }

        @DisplayName("importCompanyInfo : zipファイル解凍処理中にエラーが発生したときの挙動を確認する")
        @Test
        void iOException() throws IOException {
            when(edinetCodeListClient.download(any())).thenReturn("fileName");
            doThrow(IOException.class).when(fileOperator).decodeZipFile(any(), any());
            assertThrows(FundanalyzerFileException.class, () -> companyInteractor.importCompanyInfo());
        }
    }

    @Nested
    class importCompanyInfoZipLimit {

        @DisplayName("importCompanyInfo : 展開の上限超過は従来どおり FundanalyzerFileException になり、DB を更新しない")
        @Test
        void zipLimit() throws IOException {
            when(edinetCodeListClient.download(any())).thenReturn("fileName");
            doThrow(new github.com.ioridazo.fundanalyzer.exception.FundanalyzerZipLimitException("limit"))
                    .when(fileOperator).decodeZipFile(any(), any());

            final var e = assertThrows(FundanalyzerFileException.class, () -> companyInteractor.importCompanyInfo());

            assertEquals(github.com.ioridazo.fundanalyzer.exception.FundanalyzerZipLimitException.class,
                    e.getCause().getClass());
            verify(companyInteractor, times(0)).saveCompanyInfo();
        }
    }

    @Nested
    class updateRemovedCompany {

        @DisplayName("updateRemovedCompany : 除外フラグを有効にする")
        @Test
        void removed() {
            var inputData = CodeInputData.of("99999");
            when(companySpecification.findCompanyByCode("99999")).thenReturn(Optional.of(company()));
            assertDoesNotThrow(() -> companyInteractor.updateRemovedCompany(inputData));
            verify(companySpecification, times(1)).updateRemoved(any());
        }

        private Company company() {
            return new Company(
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    false,
                    false,
                    true
            );
        }
    }

    @Nested
    @DisplayName("updateFavoriteCompany メソッド")
    class UpdateFavoriteCompany {

        @DisplayName("updateFavoriteCompany : お気に入り登録に成功したら true を返す")
        @Test
        void registered() {
            final CodeInputData input = CodeInputData.of("1234");
            final Company company = new Company(
                    "1234", null, null, null, null, null, null, null, null, false, false, true);
            when(companySpecification.findCompanyByCode("1234")).thenReturn(Optional.of(company));
            when(companySpecification.updateFavorite(company)).thenReturn(true);

            assertEquals(true, companyInteractor.updateFavoriteCompany(input));
        }

        @DisplayName("updateFavoriteCompany : お気に入り解除なら false を返す")
        @Test
        void unregistered() {
            final CodeInputData input = CodeInputData.of("1234");
            final Company company = new Company(
                    "1234", null, null, null, null, null, null, null, null, true, false, true);
            when(companySpecification.findCompanyByCode("1234")).thenReturn(Optional.of(company));
            when(companySpecification.updateFavorite(company)).thenReturn(false);

            assertEquals(false, companyInteractor.updateFavoriteCompany(input));
        }

        @DisplayName("updateFavoriteCompany : 企業が存在しないときは FundanalyzerNotExistException")
        @Test
        void absent() {
            final CodeInputData input = CodeInputData.of("9999");
            when(companySpecification.findCompanyByCode("9999")).thenReturn(Optional.empty());

            assertThrows(
                    FundanalyzerNotExistException.class,
                    () -> companyInteractor.updateFavoriteCompany(input));
        }
    }

    @Nested
    @DisplayName("updateStarCompany メソッド")
    class UpdateStarCompany {

        @DisplayName("updateStarCompany : 注目登録に成功したら true を返す")
        @Test
        void registered() {
            final CodeInputData input = CodeInputData.of("1234");
            final Company company = new Company(
                    "1234", null, null, null, null, null, null, null, null, false, false, true);
            when(companySpecification.findCompanyByCode("1234")).thenReturn(Optional.of(company));
            when(companySpecification.updateStar(company)).thenReturn(true);

            assertEquals(true, companyInteractor.updateStarCompany(input));
        }

        @DisplayName("updateStarCompany : 注目解除なら false を返す")
        @Test
        void unregistered() {
            final CodeInputData input = CodeInputData.of("1234");
            final Company company = new Company(
                    "1234", null, null, null, null, null, null, null, null, false, true, true);
            when(companySpecification.findCompanyByCode("1234")).thenReturn(Optional.of(company));
            when(companySpecification.updateStar(company)).thenReturn(false);

            assertEquals(false, companyInteractor.updateStarCompany(input));
        }

        @DisplayName("updateStarCompany : 企業が存在しないときは FundanalyzerNotExistException")
        @Test
        void absent() {
            final CodeInputData input = CodeInputData.of("9999");
            when(companySpecification.findCompanyByCode("9999")).thenReturn(Optional.empty());

            assertThrows(
                    FundanalyzerNotExistException.class,
                    () -> companyInteractor.updateStarCompany(input));
        }
    }

    @Nested
    @DisplayName("findFavoriteCodes メソッド")
    class FindFavoriteCodes {

        @DisplayName("findFavoriteCodes : お気に入り企業の4桁コード集合を返す")
        @Test
        void returnsCodes() {
            when(companySpecification.findFavoriteCompanies()).thenReturn(
                    List.of(
                            new Company("12345", null, null, null, null, null, null, null, null, true, false, true),
                            new Company("6789", null, null, null, null, null, null, null, null, true, false, true),
                            new Company(null, null, null, null, null, null, null, null, null, true, false, true)
                    ));

            assertEquals(Set.of("1234", "6789"), companyInteractor.findFavoriteCodes());
        }
    }

    @Nested
    @DisplayName("findStarCodes メソッド")
    class FindStarCodes {

        @DisplayName("findStarCodes : 注目企業の4桁コード集合を返す")
        @Test
        void returnsCodes() {
            when(companySpecification.findStarCompanies()).thenReturn(
                    List.of(
                            new Company("12345", null, null, null, null, null, null, null, null, false, true, true),
                            new Company("6789", null, null, null, null, null, null, null, null, false, true, true),
                            new Company(null, null, null, null, null, null, null, null, null, false, true, true)
                    ));

            assertEquals(Set.of("1234", "6789"), companyInteractor.findStarCodes());
        }
    }

    @Nested
    @DisplayName("inquiryListingStatus メソッド")
    class InquiryListingStatus {

        @DisplayName("inquiryListingStatus : 上場中の場合は LISTED を返す")
        @Test
        void listed() {
            final CodeInputData input = CodeInputData.of("1234");
            when(jsoupClient.isLivedCompanyFromMinkabu("1234")).thenReturn(true);

            assertEquals(ListingStatus.LISTED, companyInteractor.inquiryListingStatus(input));
        }

        @DisplayName("inquiryListingStatus : 上場廃止の場合は DELISTED を返す")
        @Test
        void delisted() {
            final CodeInputData input = CodeInputData.of("9999");
            when(jsoupClient.isLivedCompanyFromMinkabu("9999")).thenReturn(false);

            assertEquals(ListingStatus.DELISTED, companyInteractor.inquiryListingStatus(input));
        }

        @DisplayName("inquiryListingStatus : 取得先との通信に失敗した場合は UNKNOWN を返す")
        @ParameterizedTest
        @ValueSource(strings = {"shortCircuit", "circuitBreakerRecord", "rateLimiter", "scraping"})
        void unknown(final String type) {
            final CodeInputData input = CodeInputData.of("1234");
            final RuntimeException exception = switch (type) {
                case "shortCircuit" -> new FundanalyzerShortCircuitException("minkabu open");
                case "circuitBreakerRecord" -> new FundanalyzerCircuitBreakerRecordException("403", null);
                case "rateLimiter" -> new FundanalyzerRateLimiterException("minkabu limit");
                default -> new FundanalyzerScrapingException("no html");
            };
            when(jsoupClient.isLivedCompanyFromMinkabu("1234")).thenThrow(exception);

            assertEquals(ListingStatus.UNKNOWN, companyInteractor.inquiryListingStatus(input));
        }
    }

    @Nested
    @DisplayName("updateRemovedCompany 例外パス")
    class UpdateRemovedCompanyAbsent {

        @DisplayName("updateRemovedCompany : 企業が存在しないときは FundanalyzerNotExistException")
        @Test
        void absent() {
            final CodeInputData input = CodeInputData.of("9999");
            when(companySpecification.findCompanyByCode("9999")).thenReturn(Optional.empty());

            assertThrows(
                    FundanalyzerNotExistException.class,
                    () -> companyInteractor.updateRemovedCompany(input));
        }
    }
}
