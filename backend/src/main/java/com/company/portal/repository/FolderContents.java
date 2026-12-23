package com.company.portal.repository;

import java.util.UUID;

/** How many documents one person uploaded directly into a folder. The uploader can be unknown (null). */
public interface FolderContents {

    UUID getFolderId();

    UUID getUploaderId();

    long getDocuments();
}
