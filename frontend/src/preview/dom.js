/** Everything shown is built from elements and text, never from HTML, so a file cannot run anything in the portal. */
export function make(tag, style, ...children) {
  const node = document.createElement(tag);
  if (style) Object.assign(node.style, style);
  node.append(...children.filter((child) => child !== null && child !== undefined));
  return node;
}

/** The direct children with this name, ignoring the XML prefix. */
export function kids(node, name) {
  return node ? [...node.children].filter((child) => child.localName === name) : [];
}

/** Follows a path of child names, such as `find(node, 'pPr', 'jc')`. */
export function find(node, ...names) {
  return names.reduce((current, name) => current && (kids(current, name)[0] ?? null), node ?? null);
}

export function deep(node, name) {
  return node ? node.getElementsByTagNameNS('*', name)[0] ?? null : null;
}

export function attr(node, name) {
  if (!node) return null;
  for (const attribute of node.attributes) if (attribute.localName === name) return attribute.value;
  return null;
}

export function hex(value) {
  return /^[0-9a-f]{6}$/i.test(value ?? '') ? `#${value}` : null;
}

const IMAGE_TYPES = {
  png: 'image/png', jpg: 'image/jpeg', jpeg: 'image/jpeg', gif: 'image/gif', bmp: 'image/bmp',
  webp: 'image/webp', svg: 'image/svg+xml',
};

/** Loads a picture from inside the file, or returns null for kinds that browsers cannot draw. */
export async function pictureUrl(context, name) {
  const type = IMAGE_TYPES[name?.split('.').pop().toLowerCase()];
  if (!type) return null;
  if (!context.urls.has(name)) {
    const content = await context.archive.read(name);
    if (!content) return null;
    context.urls.set(name, URL.createObjectURL(new Blob([content], { type })));
  }
  return context.urls.get(name);
}

export function placeholder(text) {
  const node = make('span', null, text);
  node.className = 'preview-placeholder';
  return node;
}

const THEME_NAMES = ['lt1', 'dk1', 'lt2', 'dk2', 'accent1', 'accent2', 'accent3', 'accent4', 'accent5', 'accent6', 'hlink', 'folHlink'];

/** The document's own colors, in the order Excel numbers them and also by name. */
export function readTheme(root) {
  const scheme = deep(root, 'clrScheme');
  const colors = {};
  THEME_NAMES.forEach((name, index) => {
    const value = find(scheme, name)?.firstElementChild;
    const color = hex(attr(value, 'lastClr') ?? attr(value, 'val'));
    colors[name] = color;
    colors[index] = color;
  });
  return colors;
}

/** Makes a color lighter (above 0) or darker (below 0). */
export function tint(color, amount) {
  if (!color || !amount) return color;
  const channel = (start) => {
    const value = parseInt(color.slice(start, start + 2), 16);
    const changed = amount > 0 ? value + (255 - value) * amount : value * (1 + amount);
    return Math.round(Math.min(255, Math.max(0, changed))).toString(16).padStart(2, '0');
  };
  return `#${channel(1)}${channel(3)}${channel(5)}`;
}
