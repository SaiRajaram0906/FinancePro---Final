package com.financepro.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;

/**
 * Saves an uploaded image under the uploads folder and returns its web path, e.g. "uploads/profile/user_2_1700000.png".
 * Files are served at /uploads/** by WebConfig.
 */
@Service
public class UploadService {

    private static final Map<String, String> IMAGE_TYPES = Map.of(
            "image/jpeg", "jpg", "image/png", "png", "image/webp", "webp", "image/gif", "gif");

    private final Path root;

    public UploadService(@Value("${financepro.upload-dir:uploads}") String dir) {
        this.root = Path.of(dir).toAbsolutePath().normalize();
    }

    public Path root() { return root; }

    /** @return web path of the saved file. Throws IllegalArgumentException with a user-friendly message. */
    public String saveImage(MultipartFile file, String folder, String prefix, long maxBytes) {
        String ext = IMAGE_TYPES.get(file.getContentType());
        if (ext == null) throw new IllegalArgumentException("Only JPG, PNG, WebP or GIF images are allowed.");
        if (file.getSize() > maxBytes) throw new IllegalArgumentException("Image must be under " + (maxBytes / 1024 / 1024) + " MB.");
        String name = prefix + "_" + System.currentTimeMillis() + "." + ext;   // never use the uploaded file name
        try {
            Path dir = root.resolve(folder);
            Files.createDirectories(dir);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not save the image. Try again.");
        }
        return "uploads/" + folder + "/" + name;
    }
}
