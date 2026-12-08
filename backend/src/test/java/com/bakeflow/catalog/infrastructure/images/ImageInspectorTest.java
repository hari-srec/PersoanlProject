package com.bakeflow.catalog.infrastructure.images;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.catalog.TestImages;
import com.bakeflow.shared.error.BakeFlowException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** ADR-059: type from content, limits, metadata and appended bytes removed by re-encoding. */
class ImageInspectorTest {

    private final ImageInspector inspector = new ImageInspector();

    private static String code(Throwable e) {
        return ((BakeFlowException) e).getErrorCode().code();
    }

    @Test
    void acceptsPngAndJpegByContent() {
        ImageInspector.CleanImage png = inspector.inspect(TestImages.png(40, 30));
        assertThat(png.contentType()).isEqualTo("image/png");
        assertThat(png.extension()).isEqualTo("png");
        assertThat(png.width()).isEqualTo(40);
        assertThat(png.height()).isEqualTo(30);

        ImageInspector.CleanImage jpeg = inspector.inspect(TestImages.jpeg(10, 10));
        assertThat(jpeg.contentType()).isEqualTo("image/jpeg");
        assertThat(jpeg.extension()).isEqualTo("jpg");
    }

    @Test
    void stripsMetadataAndAppendedPayloads() {
        byte[] withText = TestImages.pngWithText("GPS 13.0827,80.2707 secret-camera");
        assertThat(new String(withText, StandardCharsets.ISO_8859_1)).contains("secret-camera");
        assertThat(new String(inspector.inspect(withText).content(), StandardCharsets.ISO_8859_1))
                .doesNotContain("secret-camera");

        byte[] polyglot = TestImages.jpegWithTrailer("<script>alert(1)</script>");
        assertThat(new String(inspector.inspect(polyglot).content(), StandardCharsets.ISO_8859_1))
                .doesNotContain("<script>");
    }

    @Test
    void rejectsDisguisedDamagedAndUnsupportedContent() {
        byte[] text = "<?php echo 'x'; ?> pretending to be photo.png".getBytes(StandardCharsets.UTF_8);
        byte[] gif = "GIF89a\u0001\u0000\u0001\u0000".getBytes(StandardCharsets.ISO_8859_1);
        byte[] truncated = Arrays.copyOf(TestImages.jpeg(50, 50), 20);
        byte[] svg = "<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(StandardCharsets.UTF_8);
        for (byte[] bad : new byte[][] {text, gif, truncated, svg, new byte[0]}) {
            assertThatThrownBy(() -> inspector.inspect(bad))
                    .extracting(ImageInspectorTest::code)
                    .isEqualTo("CATALOG_IMAGE_INVALID");
        }
    }

    @Test
    void limitsSizeAndPixels() {
        byte[] huge = new byte[ImageInspector.MAX_BYTES + 1];
        System.arraycopy(TestImages.png(1, 1), 0, huge, 0, 8);
        assertThatThrownBy(() -> inspector.inspect(huge))
                .extracting(ImageInspectorTest::code)
                .isEqualTo("SHARED_PAYLOAD_TOO_LARGE");
        assertThatThrownBy(() -> inspector.inspect(TestImages.png(ImageInspector.MAX_DIMENSION + 1, 1)))
                .extracting(ImageInspectorTest::code)
                .isEqualTo("CATALOG_IMAGE_INVALID");
        assertThat(inspector
                        .inspect(TestImages.png(ImageInspector.MAX_DIMENSION, 1))
                        .width())
                .isEqualTo(4000);
    }
}
