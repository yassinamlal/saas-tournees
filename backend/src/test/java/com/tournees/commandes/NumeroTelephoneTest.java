package com.tournees.commandes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class NumeroTelephoneTest {

    @Test
    void lesNumerosFrancaisPassentAuFormatInternational() {
        assertThat(NumeroTelephone.normaliser("06 12 34 56 78")).isEqualTo("+33612345678");
        assertThat(NumeroTelephone.normaliser("06.12.34.56.78")).isEqualTo("+33612345678");
        assertThat(NumeroTelephone.normaliser("+33 6 12 34 56 78")).isEqualTo("+33612345678");
        assertThat(NumeroTelephone.normaliser("+33 (0)6 12 34 56 78")).isEqualTo("+33612345678");
        assertThat(NumeroTelephone.normaliser("0033612345678")).isEqualTo("+33612345678");
        assertThat(NumeroTelephone.normaliser("+32 470 12 34 56")).isEqualTo("+32470123456");
    }

    @Test
    void videOuInvalide() {
        assertThat(NumeroTelephone.normaliser("  ")).isNull();
        assertThat(NumeroTelephone.normaliserOuNull("12 34")).isNull();
        assertThatThrownBy(() -> NumeroTelephone.normaliser("06 12 34"))
            .hasMessage("Numéro de téléphone invalide « 06 12 34 »");
    }
}
