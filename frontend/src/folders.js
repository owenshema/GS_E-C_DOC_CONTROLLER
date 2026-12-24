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

/** The folders to go through to reach a folder, from the top level down to the folder itself. */
export function folderTrail(folders, id) {
  const byId = new Map(folders.map((folder) => [folder.id, folder]));
  const trail = [];
  for (let folder = byId.get(id); folder; folder = byId.get(folder.parentId)) trail.unshift(folder);
  return trail;
}

/** Files from a Mac can store accented and Korean letters in a different but equal form. */
function plain(text) {
  return text.normalize('NFC').toLowerCase();
}

export function matchesName(name, query) {
  return plain(name).includes(plain(query.trim()));
}

export function sameName(first, second) {
  return plain(first.trim()) === plain(second.trim());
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
