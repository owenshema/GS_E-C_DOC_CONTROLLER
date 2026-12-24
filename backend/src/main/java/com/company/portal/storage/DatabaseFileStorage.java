package com.company.portal.storage;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.NoSuchFileException;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** Keeps files in PostgreSQL in small pieces, for hosts such as Render's free plan that erase the disk on restart. */
@Service
@ConditionalOnProperty(name = "portal.storage.type", havingValue = "database")
public class DatabaseFileStorage implements FileStorage {

    private static final int CHUNK_BYTES = 256 * 1024;

    private final JdbcTemplate jdbcTemplate;
    private final long limitBytes;

    public DatabaseFileStorage(
            JdbcTemplate jdbcTemplate,
            @Value("${portal.storage.limit-mb}") long limitMegabytes) {
        this.jdbcTemplate = jdbcTemplate;
        this.limitBytes = limitMegabytes * 1024 * 1024;
    }

    @Override
    @Transactional
    public String store(MultipartFile file) throws IOException {
        requireSpace(file.getSize());
        String storedFilename = UUID.randomUUID().toString();
        try (InputStream input = file.getInputStream()) {
            int position = 0;
            for (byte[] chunk = input.readNBytes(CHUNK_BYTES); chunk.length > 0; chunk = input.readNBytes(CHUNK_BYTES)) {
                jdbcTemplate.update(
                        "insert into portal_file_chunks (stored_filename, position, content) values (?, ?, ?)",
                        storedFilename, position++, chunk);
            }
        }
        return storedFilename;
    }

    @Override
    @Transactional
    public String copy(String storedFilename) throws IOException {
        requireSpace(0);
        String copyFilename = UUID.randomUUID().toString();
        int copied = jdbcTemplate.update(
                "insert into portal_file_chunks (stored_filename, position, content) "
                        + "select ?, position, content from portal_file_chunks where stored_filename = ?",
                copyFilename, storedFilename);
        if (copied == 0) {
            copied = jdbcTemplate.update(
                    "insert into portal_file_chunks (stored_filename, position, content) "
                            + "select ?, piece, substring(content from piece * ? + 1 for ?) "
                            + "from portal_file_contents, generate_series(0, (octet_length(content) - 1) / ?) piece "
                            + "where stored_filename = ?",
                    copyFilename, CHUNK_BYTES, CHUNK_BYTES, CHUNK_BYTES, storedFilename);
        }
        if (copied == 0) {
            throw new NoSuchFileException(storedFilename);
        }
        return copyFilename;
    }

    /** Refuses new files before the host's own limit is reached, because the whole portal would then fail. */
    private void requireSpace(long extraBytes) {
        if (limitBytes <= 0) {
            return;
        }
        Long used = jdbcTemplate.queryForObject("select pg_database_size(current_database())", Long.class);
        if (used != null && used + extraBytes > limitBytes) {
            throw new ResponseStatusException(
                    HttpStatus.INSUFFICIENT_STORAGE,
                    "The portal's storage is full. Ask your administrator to free some space.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Resource load(String storedFilename) throws IOException {
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        int position = 0;
        for (byte[] chunk = loadChunk(storedFilename, position); chunk != null; chunk = loadChunk(storedFilename, position)) {
            content.write(chunk);
            position++;
        }
        if (position == 0) {
            loadUndivided(storedFilename, content);
        }
        return new ByteArrayResource(content.toByteArray());
    }

    private byte[] loadChunk(String storedFilename, int position) {
        return jdbcTemplate.query(
                "select content from portal_file_chunks where stored_filename = ? and position = ?",
                (row, index) -> row.getBytes(1),
                storedFilename, position).stream().findFirst().orElse(null);
    }

    /** Reads a file from before files were divided, also piece by piece. */
    private void loadUndivided(String storedFilename, ByteArrayOutputStream content) throws IOException {
        List<Integer> sizes = jdbcTemplate.queryForList(
                "select octet_length(content) from portal_file_contents where stored_filename = ?",
                Integer.class, storedFilename);
        if (sizes.isEmpty()) {
            throw new NoSuchFileException(storedFilename);
        }
        while (content.size() < sizes.getFirst()) {
            content.write(jdbcTemplate.queryForObject(
                    "select substring(content from ? for ?) from portal_file_contents where stored_filename = ?",
                    byte[].class, content.size() + 1, CHUNK_BYTES, storedFilename));
        }
    }

    @Override
    @Transactional
    public void delete(String storedFilename) {
        jdbcTemplate.update("delete from portal_file_chunks where stored_filename = ?", storedFilename);
        jdbcTemplate.update("delete from portal_file_contents where stored_filename = ?", storedFilename);
    }
}
