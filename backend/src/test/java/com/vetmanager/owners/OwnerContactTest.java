package com.vetmanager.owners;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OwnerContactTest {

    @Test
    void normalizesContactsWithoutGuessingCountryCodes() {
        assertThat(OwnerContact.phone("+52 (55) 1234-5678", "phone")).isEqualTo("525512345678");
        assertThat(OwnerContact.phone("  ", "phone")).isNull();
        assertThat(OwnerContact.email(" EJEMPLO@EXAMPLE.TEST ")).isEqualTo("ejemplo@example.test");
        assertThat(OwnerContact.name("  Ana   María  ")).isEqualTo("Ana María");
    }

    @Test
    void rejectsLettersMisplacedPlusAndOutOfRangeNumbers() {
        for (String value : new String[] {"123", "123-ABC-567", "12+345678", "1234567890123456"}) {
            assertThatThrownBy(() -> OwnerContact.phone(value, "phone")).isInstanceOf(OwnerError.class);
        }
    }

    @Test
    void escapesSearchWildcardsAndAllowsPartialTelephoneNumbers() {
        assertThat(OwnerContact.textSearch("A_%!")).isEqualTo("%A!_!%!!%");
        assertThat(OwnerContact.phoneSearch("(55) 12")).isEqualTo("%5512%");
        assertThat(OwnerContact.phoneSearch("Ana 12")).isNull();
    }
}
