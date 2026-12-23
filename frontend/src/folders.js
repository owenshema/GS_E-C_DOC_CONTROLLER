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
