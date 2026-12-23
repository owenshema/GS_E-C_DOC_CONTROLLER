import { createFolderPaths, listDocuments, uploadDocument } from './services/api';

const MAX_FILE_SIZE = 25 * 1024 * 1024;
const MAX_FOLDER_NAME = 120;
const MAX_DEPTH = 20;
const PATHS_PER_REQUEST = 500;
const PARALLEL_UPLOADS = 2;
const RETRY_DELAYS = [3000, 10000, 20000];

// Files that computers create for themselves, which nobody means to share.
const SYSTEM_FILES = /^(\.DS_Store|Thumbs\.db|desktop\.ini|~\$.*|\._.*)$/i;

/** Sorts the chosen files into those to upload and those the portal cannot accept. */
export function planFolderUpload(fileList) {
  const files = [];
  const rejected = [];
  let ignored = 0;
  Array.from(fileList).forEach((file) => {
    const path = file.webkitRelativePath || file.name;
    const folderNames = path.split('/').slice(0, -1);
    if (SYSTEM_FILES.test(file.name)) ignored += 1;
    else if (file.size === 0) rejected.push({ path, reason: 'uploadEmptyFile' });
    else if (file.size > MAX_FILE_SIZE) rejected.push({ path, reason: 'uploadTooLarge' });
    else if (folderNames.length > MAX_DEPTH) rejected.push({ path, reason: 'uploadTooDeep' });
    else if (folderNames.some((name) => name.trim().length > MAX_FOLDER_NAME)) {
      rejected.push({ path, reason: 'uploadFolderNameTooLong' });
    } else files.push({ file, path, folderNames });
  });
  return {
    name: files[0]?.folderNames[0] ?? rejected[0]?.path.split('/')[0] ?? '',
    files,
    rejected,
    ignored,
    totalSize: files.reduce((total, { file }) => total + file.size, 0),
  };
}

function wait(milliseconds) {
  return new Promise((resolve) => {
    setTimeout(resolve, milliseconds);
  });
}

/** A lost connection or a restarting server is worth another try; a refusal is not. */
function isTemporary(error) {
  return !error.status || error.status === 409 || (error.status >= 500 && error.status !== 507);
}

async function withRetries(action, isCancelled) {
  for (let attempt = 0; ; attempt += 1) {
    try {
      return await action();
    } catch (error) {
      if (!isTemporary(error) || attempt >= RETRY_DELAYS.length || isCancelled()) throw error;
      await wait(RETRY_DELAYS[attempt]);
    }
  }
}

/**
 * Recreates the folders, then uploads the files. Files already in place are skipped, so an interrupted
 * upload can be continued by choosing the same folder again.
 */
export async function runFolderUpload({ credentials, plan, parentId, isCancelled, onProgress }) {
  const folderKeys = [...new Set(plan.files.map(({ folderNames }) => JSON.stringify(folderNames)))];
  const folderIds = new Map();
  for (let start = 0; start < folderKeys.length; start += PATHS_PER_REQUEST) {
    const keys = folderKeys.slice(start, start + PATHS_PER_REQUEST);
    const ids = await withRetries(
      () => createFolderPaths(credentials, parentId || null, keys.map((key) => JSON.parse(key))),
      isCancelled,
    );
    keys.forEach((key, index) => folderIds.set(key, ids[index]));
  }

  const documentKey = (folderId, name, size) => JSON.stringify([folderId, name, size]);
  const present = new Set((await withRetries(() => listDocuments(credentials), isCancelled))
    .map((document) => documentKey(document.folderId, document.originalFilename, document.sizeBytes)));

  const result = { uploaded: 0, skipped: 0, failed: [], stoppedBy: null };
  const queue = [...plan.files];

  async function worker() {
    while (queue.length && !result.stoppedBy && !isCancelled()) {
      const { file, path, folderNames } = queue.shift();
      const folderId = folderIds.get(JSON.stringify(folderNames));
      if (present.has(documentKey(folderId, file.name.trim(), file.size))) {
        result.skipped += 1;
      } else {
        onProgress({ current: path });
        try {
          await withRetries(
            () => uploadDocument(credentials, file, folderId, '', { notify: false }),
            isCancelled,
          );
          result.uploaded += 1;
        } catch (error) {
          // Signed out, or storage full: every remaining file would fail the same way.
          if (error.status === 401 || error.status === 507) result.stoppedBy = error.message;
          result.failed.push({ path, message: error.message });
        }
      }
      onProgress({ done: result.uploaded + result.skipped + result.failed.length });
    }
  }

  await Promise.all(Array.from({ length: PARALLEL_UPLOADS }, worker));
  return { ...result, remaining: queue.length };
}
