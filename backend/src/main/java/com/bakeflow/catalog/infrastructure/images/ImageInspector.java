package com.bakeflow.catalog.infrastructure.images;

import com.bakeflow.catalog.domain.CatalogErrorCode;
import com.bakeflow.shared.error.InvalidRequestException;
import com.bakeflow.shared.error.SharedErrorCode;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import org.springframework.stereotype.Component;

/**
 * Validates and cleans uploaded product images (ADR-059): the type is detected from the <b>file content</b> (magic
 * bytes; name and declared type are ignored), the size and the pixel dimensions (read from the header before
 * decoding) are limited, and the image is decoded and re-encoded with the JDK, which drops EXIF/GPS and any other
 * metadata or appended bytes.
 */
@Component
public class ImageInspector {

    public static final int MAX_BYTES = 2 * 1024 * 1024;
    public static final int MAX_DIMENSION = 4000;

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

    /** A cleaned image ready to store. */
    public record CleanImage(byte[] content, String contentType, String extension, int width, int height) {}

    public CleanImage inspect(byte[] upload) {
        if (upload.length > MAX_BYTES) {
            throw new InvalidRequestException(SharedErrorCode.PAYLOAD_TOO_LARGE, "Images may be at most 2 MB.");
        }
        String format;
        if (startsWith(upload, JPEG)) {
            format = "jpeg";
        } else if (startsWith(upload, PNG)) {
            format = "png";
        } else {
            throw invalid("Only JPEG and PNG images are accepted.");
        }
        BufferedImage image = decode(upload, format);
        byte[] cleaned = "png".equals(format) ? encodePng(image) : encodeJpeg(image);
        return new CleanImage(
                cleaned,
                "png".equals(format) ? "image/png" : "image/jpeg",
                "png".equals(format) ? "png" : "jpg",
                image.getWidth(),
                image.getHeight());
    }

    private static BufferedImage decode(byte[] bytes, String format) {
        Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(format);
        if (!readers.hasNext()) {
            throw invalid("Unsupported image.");
        }
        ImageReader reader = readers.next();
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            reader.setInput(input, true, true);
            int width = reader.getWidth(0);
            int height = reader.getHeight(0);
            if (width < 1 || height < 1 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
                throw invalid("Images may be at most " + MAX_DIMENSION + " × " + MAX_DIMENSION + " pixels.");
            }
            BufferedImage image = reader.read(0);
            if (image == null) {
                throw invalid("The image could not be read.");
            }
            return image;
        } catch (IOException | RuntimeException e) {
            if (e instanceof InvalidRequestException rejected) {
                throw rejected;
            }
            throw invalid("The image is damaged or not a valid JPEG/PNG file.");
        } finally {
            reader.dispose();
        }
    }

    private static byte[] encodePng(BufferedImage image) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, "png", out)) {
                throw invalid("The image could not be processed.");
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw invalid("The image could not be processed.");
        }
    }

    private static byte[] encodeJpeg(BufferedImage source) {
        BufferedImage rgb = source;
        if (source.getType() != BufferedImage.TYPE_INT_RGB) {
            rgb = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = rgb.createGraphics();
            g.drawImage(source, 0, 0, java.awt.Color.WHITE, null);
            g.dispose();
        }
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageOutputStream output = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(output);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.9f);
            writer.write(null, new IIOImage(rgb, null, null), param);
            output.flush();
            return out.toByteArray();
        } catch (IOException e) {
            throw invalid("The image could not be processed.");
        } finally {
            writer.dispose();
        }
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        return bytes.length >= prefix.length && Arrays.equals(bytes, 0, prefix.length, prefix, 0, prefix.length);
    }

    private static InvalidRequestException invalid(String detail) {
        return new InvalidRequestException(CatalogErrorCode.IMAGE_INVALID, detail);
    }
}
