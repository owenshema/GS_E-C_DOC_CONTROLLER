package com.company.portal.storage;

import java.io.IOException;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

public interface FileStorage {

    /** Stores the file and returns the generated name to load it by. */
    String store(MultipartFile file) throws IOException;

    String copy(String storedFilename) throws IOException;

    Resource load(String storedFilename) throws IOException;

    void delete(String storedFilename) throws IOException;
}
