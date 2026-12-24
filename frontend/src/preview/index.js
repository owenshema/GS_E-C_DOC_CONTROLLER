import { openArchive } from './archive';
import { make } from './dom';

const MAX_TEXT = 500000;
const EXTENSIONS = {
  pdf: 'application/pdf',
  png: 'image/png', jpg: 'image/jpeg', jpeg: 'image/jpeg', jfif: 'image/jpeg', gif: 'image/gif', webp: 'image/webp',
  bmp: 'image/bmp', svg: 'image/svg+xml', avif: 'image/avif', ico: 'image/x-icon',
  mp4: 'video/mp4', m4v: 'video/mp4', webm: 'video/webm', mov: 'video/mp4',
  mp3: 'audio/mpeg', wav: 'audio/wav', m4a: 'audio/mp4', ogg: 'audio/ogg',
};

const startsWith = (bytes, ...values) => values.every((value, index) => bytes[index] === value);

/** Files from older Korean programs do not use UTF-8. Returns null when the file is not text at all. */
function decodeText(bytes) {
  if (startsWith(bytes, 0xff, 0xfe)) return new TextDecoder('utf-16le').decode(bytes);
  if (startsWith(bytes, 0xfe, 0xff)) return new TextDecoder('utf-16be').decode(bytes);
  if (bytes.subarray(0, 65536).includes(0)) return null;
  for (const encoding of ['utf-8', 'euc-kr']) {
    try {
      return new TextDecoder(encoding, { fatal: true }).decode(bytes);
    } catch {
      // Try the next one.
    }
  }
  return null;
}

function listArchive(archive, formatBytes) {
  const rows = archive.entries.filter(({ name }) => !name.endsWith('/')).slice(0, 2000).map(({ name, size }) => (
    make('li', null, make('span', null, name), make('small', null, formatBytes(size)))
  ));
  const list = make('ul', null, ...rows);
  list.className = 'archive-list';
  return list;
}

/**
 * Prepares a file for showing. Everything happens in this browser; the file is not sent anywhere.
 * The result is a `media` file the browser can show by itself, `pages` built here, or `none`.
 */
export async function preparePreview(blob, filename, { formatBytes, labels }) {
  const bytes = new Uint8Array(await blob.arrayBuffer());
  const urls = new Map();
  const release = () => urls.forEach((url) => URL.revokeObjectURL(url));
  const extension = filename.includes('.') ? filename.split('.').pop().toLowerCase() : '';
  let type = EXTENSIONS[extension];
  if (startsWith(bytes, 0x25, 0x50, 0x44, 0x46)) type = 'application/pdf';
  else if (startsWith(bytes, 0x89, 0x50, 0x4e, 0x47)) type = 'image/png';
  else if (startsWith(bytes, 0xff, 0xd8, 0xff)) type = 'image/jpeg';
  else if (startsWith(bytes, 0x47, 0x49, 0x46, 0x38)) type = 'image/gif';
  if (type) return { kind: 'media', type, file: new Blob([bytes], { type }), release };

  if (startsWith(bytes, 0x50, 0x4b, 0x03, 0x04)) {
    const archive = openArchive(bytes);
    const context = { archive, labels, urls };
    try {
      let pages;
      if (archive.has('word/document.xml')) pages = await (await import('./word')).default(context);
      else if (archive.has('xl/workbook.xml')) pages = await (await import('./sheet')).default(context);
      else if (archive.has('ppt/presentation.xml')) pages = await (await import('./slides')).default(context);
      if (pages?.length) return { kind: 'pages', pages, simplified: true, release };
    } catch (error) {
      release();
      throw error;
    }
    return extension === 'zip'
      ? { kind: 'pages', pages: [{ content: listArchive(archive, formatBytes) }], release }
      : { kind: 'none', release };
  }

  const text = decodeText(bytes);
  if (text === null) return { kind: 'none', release };
  const separator = { csv: ',', tsv: '\t' }[extension];
  const table = separator && (await import('./sheet')).renderDelimited(text, separator, labels);
  const plain = make('pre', null, text.slice(0, MAX_TEXT), text.length > MAX_TEXT ? `\n\n${labels.truncated}` : null);
  return { kind: 'pages', pages: [{ content: table || plain }], release };
}
