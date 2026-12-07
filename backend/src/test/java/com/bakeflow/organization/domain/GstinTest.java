package com.bakeflow.organization.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GstinTest {

    @ParameterizedTest
    @ValueSource(strings = {"33AABCC1234D1ZI", "33AAACD5678E1ZS", "33AABCT9999K1ZI"})
    void acceptsTamilNaduGstinsWithCorrectCheckDigit(String value) {
        Gstin gstin = new Gstin(value);
        assertThat(gstin.value()).isEqualTo(value);
        assertThat(gstin.stateCode()).isEqualTo("33");
        assertThat(gstin).hasToString(value);
    }

    @Test
    void checkDigitMatchesPublishedGstinsOfOtherStates() {
        // real, publicly listed GSTINs (valid check digits), used only to prove the algorithm
        assertThat(Gstin.checkCharacter("27AAPFU0939F1Z")).isEqualTo('V');
        assertThat(Gstin.checkCharacter("29AAGCB7383J1Z")).isEqualTo('4');
        assertThat(Gstin.checkCharacter("07AAGFF2194N1Z")).isEqualTo('1');
        assertThat(Gstin.checkCharacter("24AAACC1206D1Z")).isEqualTo('M');
    }

    @Test
    void rejectsWrongCheckDigit() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Gstin("33AABCC1234D1Z5"))
                .withMessageContaining("check digit");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"33AABCC1234D1Z", "33AABCC1234D1ZII", "", "33AABCC1234D0ZI", "33AABCC1234D1YI", "3XAABCC1234D1ZI"
            })
    void rejectsWrongFormat(String value) {
        assertThatIllegalArgumentException().isThrownBy(() -> new Gstin(value)).withMessageContaining("format");
    }

    @Test
    void requiresZAtPosition14() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Gstin("33AABCC1234D1AI"))
                .withMessageContaining("format");
    }

    @Test
    void normalisesCaseAndWhitespace() {
        assertThat(Gstin.of("  33aabcc1234d1zi ").value()).isEqualTo("33AABCC1234D1ZI");
        assertThatIllegalArgumentException().isThrownBy(() -> new Gstin("33aabcc1234d1zi"));
    }

    @Test
    void rejectsOtherStatesEvenWithValidCheckDigit() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Gstin("27AAPFU0939F1ZV"))
                .withMessageContaining("Tamil Nadu");
    }

    @Test
    void checkCharacterRejectsInvalidCharacters() {
        assertThatIllegalArgumentException().isThrownBy(() -> Gstin.checkCharacter("33aabcc1234d1z"));
    }
}
