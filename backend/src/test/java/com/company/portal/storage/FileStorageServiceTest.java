package com.company.portal.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class FileStorageServiceTest {

    @TempDir
    Path storageDirectory;

    @Test
    void storesFilesUnderGeneratedNamesAndRejectsTraversal() throws Exception {
        FileStorageService storage = new FileStorageService(storageDirectory.toString());
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "proposal.txt",
                "text/plain",
                "document contents".getBytes(StandardCharsets.UTF_8));

        String storedFilename = storage.store(file);

        assertThat(storedFilename).matches("[0-9a-fA-F-]{36}");
        assertThat(Files.readString(storageDirectory.resolve(storedFilename)))
                .isEqualTo("document contents");
        assertThatThrownBy(() -> storage.load("..\\outside.txt"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
