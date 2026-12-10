package com.vetmanager.pets;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PetRulesTest {
    @Test
    void calculatesAgeAtReferenceDateAndRejectsInconsistentBirth() {
        LocalDate today = LocalDate.of(2026, 11, 4);
        assertThat(PetRules.age(LocalDate.of(2023, 10, 3), today)).isEqualTo(new PetDtos.Age(3, 1, 1));
        assertThat(PetRules.age(null, today)).isNull();
        assertThatThrownBy(() -> PetRules.birth(today.plusDays(1), PetDtos.BirthPrecision.EXACTA, today))
                .isInstanceOf(PetError.class);
        assertThatThrownBy(() -> PetRules.birth(null, PetDtos.BirthPrecision.ESTIMADA, today))
                .isInstanceOf(PetError.class);
    }

    @Test
    void microchipPreservesLeadingZeros() {
        assertThat(PetRules.microchip(" 000123456789012 ")).isEqualTo("000123456789012");
        assertThatThrownBy(() -> PetRules.microchip("1234")).isInstanceOf(PetError.class);
    }

    @Test
    void photoChecksBinaryFormatAndReencodes() throws Exception {
        var png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", png);
        byte[] result = PetPhoto.sanitize(new MockMultipartFile("file", "example.png", "image/png", png.toByteArray()));
        assertThat(result).startsWith((byte) 0xff, (byte) 0xd8);
        assertThatThrownBy(() -> PetPhoto.sanitize(new MockMultipartFile("file", "fake.jpg", "image/jpeg", new byte[]{1})))
                .isInstanceOf(PetError.class);
    }
}
