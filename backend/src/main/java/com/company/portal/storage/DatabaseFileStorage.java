package com.company.portal.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.NoSuchFileException;
import java.util.List;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/** Keeps files in PostgreSQL, for hosts such as Render's free plan that erase the disk on restart. */
@Service
@ConditionalOnProperty(name = "portal.storage.type", havingValue = "database")
public class DatabaseFileStorage implements FileStorage {

    private final JdbcTemplate jdbcTemplate;

    public DatabaseFileStorage(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public String store(MultipartFile file) throws IOException {
        String storedFilename = UUID.randomUUID().toString();
        try (InputStream input = file.getInputStream()) {
            jdbcTemplate.update(
                    "insert into portal_file_contents (stored_filename, content) values (?, ?)",
                    statement -> {
                        statement.setString(1, storedFilename);
                        statement.setBinaryStream(2, input, file.getSize());
                    });
        }
        return storedFilename;
    }

    @Override
    public String copy(String storedFilename) throws IOException {
        String copyFilename = UUID.randomUUID().toString();
        int copied = jdbcTemplate.update(
                "insert into portal_file_contents (stored_filename, content) "
                        + "select ?, content from portal_file_contents where stored_filename = ?",
                copyFilename, storedFilename);
        if (copied == 0) {
            throw new NoSuchFileException(storedFilename);
        }
        return copyFilename;
    }

    @Override
    public Resource load(String storedFilename) throws IOException {
        List<byte[]> contents = jdbcTemplate.query(
                "select content from portal_file_contents where stored_filename = ?",
                (row, index) -> row.getBytes(1),
                storedFilename);
        if (contents.isEmpty()) {
            throw new NoSuchFileException(storedFilename);
        }
        return new ByteArrayResource(contents.getFirst());
    }

    @Override
    public void delete(String storedFilename) {
        jdbcTemplate.update("delete from portal_file_contents where stored_filename = ?", storedFilename);
    }
}
