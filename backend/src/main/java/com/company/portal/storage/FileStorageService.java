package com.company.portal.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/** Keeps files on this computer's disk. This is the default. */
@Service
@ConditionalOnProperty(name = "portal.storage.type", havingValue = "disk", matchIfMissing = true)
public class FileStorageService implements FileStorage {

    private final Path root;

    public FileStorageService(@Value("${portal.storage.location:uploads}") String location) {
        this.root = Path.of(location).toAbsolutePath().normalize();
    }

    @Override
    public String store(MultipartFile file) throws IOException {
        Files.createDirectories(root);
        String storedFilename = UUID.randomUUID().toString();
        Path destination = resolve(storedFilename);

        try (InputStream input = file.getInputStream()) {
            Files.copy(input, destination, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            try {
                Files.deleteIfExists(destination);
            } catch (IOException cleanupException) {
                exception.addSuppressed(cleanupException);
            }
            throw exception;
        }

        return storedFilename;
    }

    @Override
    public String copy(String storedFilename) throws IOException {
        String copyFilename = UUID.randomUUID().toString();
        Files.copy(resolve(storedFilename), resolve(copyFilename));
        return copyFilename;
    }

    @Override
    public Resource load(String storedFilename) throws IOException {
        Path path = resolve(storedFilename);
        if (!Files.isRegularFile(path)) {
            throw new java.nio.file.NoSuchFileException(storedFilename);
        }
        return new FileSystemResource(path);
    }

    @Override
    public void delete(String storedFilename) throws IOException {
        Files.deleteIfExists(resolve(storedFilename));
    }

    private Path resolve(String storedFilename) {
        if (storedFilename == null || !storedFilename.matches("[0-9a-fA-F-]{36}")) {
            throw new IllegalArgumentException("Invalid stored filename.");
        }

        Path path = root.resolve(storedFilename).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Invalid stored filename.");
        }
        return path;
    }
}
