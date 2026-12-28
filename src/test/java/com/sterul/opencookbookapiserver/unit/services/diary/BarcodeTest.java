package com.sterul.opencookbookapiserver.unit.services.diary;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.services.diary.Barcode;

class BarcodeTest {

    @ParameterizedTest
    @CsvSource({"4006381333931,4006381333931", "96385074,96385074", "036000291452,0036000291452"})
    void readsWhatIsPrintedOnPackages(String typed, String gtin) {
        assertEquals(gtin, Barcode.gtin(typed));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "4006381333930", "400638133393", "abcdefghijklm", "40063813339311"})
    void refusesWhatIsNoBarcode(String typed) {
        assertEquals(ApiErrorCode.VALIDATION_FAILED,
                assertThrows(ApiException.class, () -> Barcode.gtin(typed)).getErrorCode());
    }

    @Test
    void refusesWhatTheShopWeighedOut() {
        assertEquals(ApiErrorCode.SHOP_BARCODE,
                assertThrows(ApiException.class, () -> Barcode.gtin("2012345678903")).getErrorCode());
    }
}
