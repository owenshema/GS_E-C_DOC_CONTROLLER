const MAX_ENTRY_SIZE = 80 * 1024 * 1024;

async function inflate(bytes) {
  const reader = new Blob([bytes]).stream().pipeThrough(new DecompressionStream('deflate-raw')).getReader();
  const parts = [];
  let size = 0;
  for (let part = await reader.read(); !part.done; part = await reader.read()) {
    size += part.value.length;
    // A small file can unpack to an enormous one, which would freeze the page.
    if (size > MAX_ENTRY_SIZE) {
      reader.cancel();
      throw new Error('The file is too large to preview.');
    }
    parts.push(part.value);
  }
  return new Uint8Array(await new Blob(parts).arrayBuffer());
}

/** Opens a ZIP file. Word, Excel and PowerPoint files are ZIP files with XML inside. */
export function openArchive(bytes) {
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  let end = bytes.length - 22;
  while (end >= 0 && view.getUint32(end, true) !== 0x06054b50) end -= 1;
  if (end < 0) throw new Error('The file is damaged.');

  const entries = new Map();
  let position = view.getUint32(end + 16, true);
  for (let count = view.getUint16(end + 10, true); count > 0; count -= 1) {
    if (view.getUint32(position, true) !== 0x02014b50) throw new Error('The file is damaged.');
    const flags = view.getUint16(position + 8, true);
    const nameLength = view.getUint16(position + 28, true);
    const nameBytes = bytes.subarray(position + 46, position + 46 + nameLength);
    let name;
    try {
      name = new TextDecoder('utf-8', { fatal: true }).decode(nameBytes);
    } catch {
      // Korean Windows writes names this way.
      name = new TextDecoder('euc-kr').decode(nameBytes);
    }
    entries.set(name, {
      name,
      encrypted: (flags & 1) === 1,
      method: view.getUint16(position + 10, true),
      packedSize: view.getUint32(position + 20, true),
      size: view.getUint32(position + 24, true),
      offset: view.getUint32(position + 42, true),
    });
    position += 46 + nameLength + view.getUint16(position + 30, true) + view.getUint16(position + 32, true);
  }

  async function read(name) {
    const entry = entries.get(name);
    if (!entry) return null;
    const start = entry.offset + 30
      + view.getUint16(entry.offset + 26, true) + view.getUint16(entry.offset + 28, true);
    const packed = bytes.subarray(start, start + entry.packedSize);
    return entry.method === 0 ? packed : inflate(packed);
  }

  async function xml(name) {
    const content = await read(name);
    if (!content) return null;
    return new DOMParser().parseFromString(new TextDecoder().decode(content), 'application/xml').documentElement;
  }

  /** The files a part refers to, by id, with their full names inside the archive. */
  async function relations(name) {
    const slash = name.lastIndexOf('/') + 1;
    const root = await xml(`${name.slice(0, slash)}_rels/${name.slice(slash)}.rels`);
    const result = new Map();
    for (const relation of root?.children ?? []) {
      const target = relation.getAttribute('Target') ?? '';
      if (relation.getAttribute('TargetMode') !== 'External') {
        result.set(relation.getAttribute('Id'), {
          type: (relation.getAttribute('Type') ?? '').split('/').pop(),
          target: decodeURIComponent(new URL(target, `http://archive/${name}`).pathname.slice(1)),
        });
      }
    }
    return result;
  }

  return { entries: [...entries.values()], has: (name) => entries.has(name), read, relations, xml };
}
