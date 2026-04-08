package com.nexus.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class StorageService {

    private final Path rootPath;

    public StorageService(@Value("${app.storage.root:./data/uploads}") String root) {
        this.rootPath = Paths.get(root).toAbsolutePath().normalize();
    }

    public String storeDocument(String kbId, String docId, String fileName, byte[] bytes) {
        try {
            String safeName = StringUtils.hasText(fileName) ? fileName.replaceAll("[^a-zA-Z0-9._-]", "_") : "document.bin";
            Path directory = rootPath.resolve(kbId);
            Files.createDirectories(directory);
            Path target = directory.resolve(docId + "-" + safeName);
            Files.write(target, bytes);
            return target.toString();
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to store document", exception);
        }
    }

    public byte[] readBytes(String storagePath) {
        try {
            return Files.readAllBytes(Path.of(storagePath));
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to read stored document", exception);
        }
    }

    public void delete(String storagePath) {
        if (!StringUtils.hasText(storagePath)) {
            return;
        }
        try {
            Files.deleteIfExists(Path.of(storagePath));
        } catch (IOException ignored) {
        }
    }
}
