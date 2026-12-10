package com.vetmanager.pets;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.web.multipart.MultipartFile;

final class PetPhoto {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private PetPhoto() {}

    static byte[] sanitize(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) throw invalid();
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(file.getBytes()))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw invalid();
            var reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!format.equalsIgnoreCase("JPEG") && !format.equalsIgnoreCase("PNG")) throw invalid();
                reader.setInput(stream, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 2048 || height > 2048) throw invalid();
                BufferedImage decoded = reader.read(0);
                BufferedImage safe = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                var graphics = safe.createGraphics();
                try {
                    graphics.drawImage(decoded, 0, 0, java.awt.Color.WHITE, null);
                } finally {
                    graphics.dispose();
                }
                try (var output = new ByteArrayOutputStream()) {
                    if (!ImageIO.write(safe, "jpeg", output) || output.size() > MAX_BYTES) throw invalid();
                    return output.toByteArray();
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException exception) {
            throw invalid();
        }
    }

    private static PetError invalid() {
        return PetError.invalid("Usa una foto JPEG o PNG de hasta 2 MiB y 2048 × 2048 píxeles.");
    }
}
