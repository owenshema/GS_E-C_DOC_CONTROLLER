/** The ids of a folder and everything inside it, at any depth. */
export function folderAndSubfolders(folders, id) {
  const ids = new Set([id]);
  // The server lists every folder after its parent, so one pass is enough.
  folders.forEach((folder) => {
    if (ids.has(folder.parentId)) ids.add(folder.id);
  });
  return ids;
}

export function folderPath(folders, document) {
  return folders.find((folder) => folder.id === document.folderId)?.path ?? document.folderName;
}

export function folderDepth(folder) {
  return folder.path.split(' / ').length - 1;
}

/** Files from a Mac can store accented and Korean letters in a different but equal form. */
export function matchesName(name, query) {
  const plain = (text) => text.normalize('NFC').toLowerCase();
  return plain(name).includes(plain(query.trim()));
}

/** How many documents each folder holds, including those in its subfolders. */
export function countDocuments(folders, documents) {
  const counts = new Map(folders.map((folder) => [folder.id, 0]));
  documents.forEach(({ folderId }) => counts.set(folderId, (counts.get(folderId) ?? 0) + 1));
  // Children follow their parents in the list, so going backwards adds up from the inside out.
  [...folders].reverse().forEach(({ id, parentId }) => {
    if (parentId) counts.set(parentId, counts.get(parentId) + counts.get(id));
  });
  return counts;
}
