package com.bakeflow.catalog;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;

/** Generates real images (and disguised or damaged ones) for upload tests. */
public final class TestImages {

    private TestImages() {}

    public static byte[] png(int width, int height) {
        return write(image(width, height), "png");
    }

    public static byte[] jpeg(int width, int height) {
        return write(image(width, height), "jpeg");
    }

    /** A PNG carrying a tEXt chunk ("Comment" = text), standing in for location or camera metadata. */
    public static byte[] pngWithText(String text) {
        BufferedImage image = image(20, 20);
        ImageWriter writer = ImageIO.getImageWritersByFormatName("png").next();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageOutputStream output = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(output);
            IIOMetadata metadata =
                    writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(image), null);
            IIOMetadataNode entry = new IIOMetadataNode("tEXtEntry");
            entry.setAttribute("keyword", "Comment");
            entry.setAttribute("value", text);
            IIOMetadataNode textNode = new IIOMetadataNode("tEXt");
            textNode.appendChild(entry);
            IIOMetadataNode root = new IIOMetadataNode("javax_imageio_png_1.0");
            root.appendChild(textNode);
            metadata.mergeTree("javax_imageio_png_1.0", root);
            writer.write(new IIOImage(image, null, metadata));
            output.flush();
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
    }

    /** A valid JPEG followed by extra bytes (a polyglot trick). */
    public static byte[] jpegWithTrailer(String trailer) {
        byte[] jpeg = jpeg(20, 20);
        byte[] extra = trailer.getBytes(StandardCharsets.UTF_8);
        byte[] all = new byte[jpeg.length + extra.length];
        System.arraycopy(jpeg, 0, all, 0, jpeg.length);
        System.arraycopy(extra, 0, all, jpeg.length, extra.length);
        return all;
    }

    private static BufferedImage image(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        g.setColor(new Color(200, 120, 60));
        g.fillRect(0, 0, width, height);
        g.dispose();
        return image;
    }

    private static byte[] write(BufferedImage image, String format) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, format, out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
