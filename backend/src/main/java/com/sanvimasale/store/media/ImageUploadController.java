package com.sanvimasale.store.media;

import com.sanvimasale.store.fulfilment.FulfilmentException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/catalog/uploads")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN_OPS') and hasAuthority('catalog:write')")
public class ImageUploadController {

    public record Uploaded(String url) {}

    private static final int MAX_BYTES = 2 * 1024 * 1024;

    private final MediaProperties properties;

    public ImageUploadController(MediaProperties properties) {
        this.properties = properties;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Uploaded upload(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new FulfilmentException(HttpStatus.BAD_REQUEST, "Choose an image up to 2 MB.");
        }
        byte[] bytes = file.getBytes();
        String name = UUID.randomUUID() + "." + extension(bytes);
        Path directory = Path.of(properties.uploadDir()).toAbsolutePath();
        Files.createDirectories(directory);
        Files.write(directory.resolve(name), bytes);
        return new Uploaded("/media/uploads/" + name);
    }

    /** Decides the type from the file content; the client's file name and content type are ignored. */
    private String extension(byte[] bytes) {
        if (startsWith(bytes, 0, 0x89, 'P', 'N', 'G')) return "png";
        if (startsWith(bytes, 0, 0xFF, 0xD8, 0xFF)) return "jpg";
        if (startsWith(bytes, 0, 'R', 'I', 'F', 'F') && startsWith(bytes, 8, 'W', 'E', 'B', 'P')) return "webp";
        throw new FulfilmentException(HttpStatus.BAD_REQUEST, "Only PNG, JPEG or WebP images are accepted.");
    }

    private boolean startsWith(byte[] bytes, int offset, int... signature) {
        if (bytes.length < offset + signature.length) return false;
        byte[] expected = new byte[signature.length];
        for (int i = 0; i < signature.length; i++) expected[i] = (byte) signature[i];
        return Arrays.equals(bytes, offset, offset + signature.length, expected, 0, expected.length);
    }
}
