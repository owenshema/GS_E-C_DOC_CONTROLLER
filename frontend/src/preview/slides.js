import { attr, deep, find, hex, kids, make, pictureUrl, placeholder, readTheme, tint } from './dom';

const PIXEL = 9525;
const ALIGN = { ctr: 'center', r: 'right', just: 'justify', dist: 'justify' };
const ANCHOR = { ctr: 'center', b: 'flex-end' };
const ALIASES = { tx1: 'dk1', bg1: 'lt1', tx2: 'dk2', bg2: 'lt2' };

function colorOf(node, theme) {
  const value = node && [...node.children].find((child) => /Clr$/.test(child.localName));
  if (!value) return null;
  const name = attr(value, 'val');
  let color = value.localName === 'schemeClr'
    ? theme[theme.map?.[name] ?? ALIASES[name] ?? name]
    : hex(attr(value, 'lastClr') ?? name);
  if (value.localName === 'prstClr') color = { white: '#ffffff', black: '#000000' }[name] ?? null;
  const part = (child) => Number(attr(find(value, child), 'val') ?? 0) / 100000;
  if (find(value, 'lumOff')) color = tint(color, part('lumOff'));
  else if (find(value, 'lumMod')) color = tint(color, part('lumMod') - 1);
  else if (find(value, 'shade')) color = tint(color, part('shade') - 1);
  else if (find(value, 'tint')) color = tint(color, 1 - part('tint'));
  const alpha = find(value, 'alpha');
  return color && alpha ? `${color}${Math.round(part('alpha') * 255).toString(16).padStart(2, '0')}` : color;
}

async function fillOf(node, part) {
  const solid = colorOf(find(node, 'solidFill'), part.theme);
  if (solid) return { background: solid };
  const stops = kids(find(node, 'gradFill', 'gsLst'), 'gs').map((stop) => colorOf(stop, part.theme)).filter(Boolean);
  if (stops.length > 1) return { background: `linear-gradient(${stops.join(', ')})` };
  const picture = find(node, 'blipFill', 'blip');
  const url = picture && await pictureUrl(part, part.relations.get(attr(picture, 'embed'))?.target);
  return url ? { background: `center / 100% 100% no-repeat url("${url}")` } : {};
}

function box(node) {
  const offset = find(node, 'off');
  const size = find(node, 'ext');
  if (!offset || !size) return null;
  return {
    x: Number(attr(offset, 'x')), y: Number(attr(offset, 'y')),
    width: Number(attr(size, 'cx')), height: Number(attr(size, 'cy')),
    turn: Number(attr(node, 'rot') ?? 0) / 60000,
    flip: `${attr(node, 'flipH') === '1' ? ' scaleX(-1)' : ''}${attr(node, 'flipV') === '1' ? ' scaleY(-1)' : ''}`,
  };
}

function place(node, area, group) {
  if (!area) return;
  Object.assign(node.style, {
    position: 'absolute',
    left: `${((area.x - group.x) * group.scaleX + group.left) / PIXEL}px`,
    top: `${((area.y - group.y) * group.scaleY + group.top) / PIXEL}px`,
    width: `${(area.width * group.scaleX) / PIXEL}px`,
    height: `${(area.height * group.scaleY) / PIXEL}px`,
  });
  if (area.turn || area.flip) node.style.transform = `rotate(${area.turn}deg)${area.flip}`;
}

/** A slide's text boxes take their place and style from the box of the same kind in the layout and master. */
function inherited(shape, part) {
  const kind = deep(find(shape, 'nvSpPr') ?? find(shape, 'nvPicPr'), 'ph');
  if (!kind) return { kind: null, sources: [] };
  const type = attr(kind, 'type') ?? 'body';
  const index = attr(kind, 'idx');
  const same = { ctrTitle: 'title', subTitle: 'body', obj: 'body' };
  const sources = part.parents.map((tree) => {
    const options = kids(tree, 'sp').map((node) => [node, deep(find(node, 'nvSpPr'), 'ph')]).filter(([, other]) => other);
    const match = options.find(([, other]) => index !== null && attr(other, 'idx') === index)
      ?? options.find(([, other]) => (attr(other, 'type') ?? 'body') === type)
      ?? options.find(([, other]) => (same[attr(other, 'type')] ?? attr(other, 'type') ?? 'body') === (same[type] ?? type));
    return match?.[0];
  }).filter(Boolean);
  return { kind: same[type] ?? type, sources };
}

function textStyle(properties, theme, scale) {
  const style = {};
  if (attr(properties, 'sz')) style.fontSize = `${((Number(attr(properties, 'sz')) / 100) * 4 * scale) / 3}px`;
  if (attr(properties, 'b')) style.fontWeight = attr(properties, 'b') === '1' ? '700' : '400';
  if (attr(properties, 'i') === '1') style.fontStyle = 'italic';
  if (attr(properties, 'u') && attr(properties, 'u') !== 'none') style.textDecoration = 'underline';
  const color = colorOf(find(properties, 'solidFill'), theme);
  if (color) style.color = color;
  const font = attr(find(properties, 'latin'), 'typeface');
  if (font && !font.startsWith('+')) style.fontFamily = `${JSON.stringify(font)}, sans-serif`;
  return style;
}

/** `color` is the shape's own text color, which comes before the slide's general one. */
function text(body, part, { kind, sources }, color) {
  const settings = [body, ...sources.map((node) => find(node, 'txBody'))].map((node) => find(node, 'bodyPr'));
  const setting = (name) => settings.map((node) => attr(node, name)).find((value) => value !== null);
  const scale = Number(attr(find(settings[0], 'normAutofit'), 'fontScale') ?? 100000) / 100000;
  const master = find(part.textStyles, kind === 'title' ? 'titleStyle' : kind === 'body' ? 'bodyStyle' : 'otherStyle');
  const lists = [master, ...sources.map((node) => find(node, 'txBody', 'lstStyle')).reverse(), find(body, 'lstStyle')];
  const inset = (name, fallback) => `${Number(setting(name) ?? fallback) / PIXEL}px`;
  const result = make('div', {
    display: 'flex', flexDirection: 'column', width: '100%', height: '100%',
    justifyContent: ANCHOR[setting('anchor')] ?? 'flex-start',
    padding: `${inset('tIns', 45720)} ${inset('rIns', 91440)} ${inset('bIns', 45720)} ${inset('lIns', 91440)}`,
    whiteSpace: setting('wrap') === 'none' ? 'pre' : 'pre-wrap',
  });
  const numbers = [];
  for (const node of kids(body, 'p')) {
    const own = find(node, 'pPr');
    const level = Number(attr(own, 'lvl') ?? 0);
    const levels = [...lists.map((list) => find(list, `lvl${level + 1}pPr`)), own].filter(Boolean);
    const last = (read) => levels.map(read).filter((value) => value !== null && value !== undefined).pop();
    const base = Object.assign({ fontSize: `${24 * scale}px` }, ...levels.map((item) => ({
      ...textStyle(find(item, 'defRPr'), part.theme, scale),
      ...(color && item.parentNode === master ? { color } : {}),
    })));
    const margin = Number(last((item) => attr(item, 'marL')) ?? 0) / PIXEL;
    const line = make('p', {
      margin: '0 0 0.2em', textAlign: ALIGN[last((item) => attr(item, 'algn'))] ?? 'left',
      marginLeft: `${margin}px`, textIndent: `${Number(last((item) => attr(item, 'indent')) ?? 0) / PIXEL}px`, ...base,
    });
    const bullet = last((item) => [...item.children].find((child) => ['buNone', 'buChar', 'buAutoNum'].includes(child.localName)));
    const hasText = kids(node, 'r').length > 0;
    numbers.length = level + 1;
    if (bullet?.localName === 'buAutoNum') numbers[level] = (numbers[level] ?? 0) + 1;
    if (hasText && bullet?.localName === 'buChar') line.append(/^[\u2010-\u2bff-]$/.test(attr(bullet, 'char')) ? attr(bullet, 'char') : '•', '\u2002');
    if (hasText && bullet?.localName === 'buAutoNum') line.append(`${numbers[level]}.\u2002`);
    for (const child of node.children) {
      if (child.localName === 'br') line.append(make('br'));
      if (['r', 'fld'].includes(child.localName)) {
        line.append(make('span', textStyle(find(child, 'rPr'), part.theme, scale), find(child, 't')?.textContent ?? ''));
      }
    }
    if (!line.textContent) line.append(make('br'));
    result.append(line);
  }
  return result;
}

async function shapeTable(node, part) {
  const columns = kids(find(node, 'tblGrid'), 'gridCol').map((column) => make('col', { width: `${Number(attr(column, 'w')) / PIXEL}px` }));
  const body = make('tbody');
  for (const rowNode of kids(node, 'tr')) {
    const row = make('tr', { height: `${Number(attr(rowNode, 'h')) / PIXEL}px` });
    for (const cellNode of kids(rowNode, 'tc')) {
      if (attr(cellNode, 'hMerge') === '1' || attr(cellNode, 'vMerge') === '1') continue;
      const cell = make('td', await fillOf(find(cellNode, 'tcPr'), part));
      cell.colSpan = Number(attr(cellNode, 'gridSpan') ?? 1);
      cell.rowSpan = Number(attr(cellNode, 'rowSpan') ?? 1);
      cell.append(text(find(cellNode, 'txBody'), part, { kind: 'other', sources: [] }));
      row.append(cell);
    }
    body.append(row);
  }
  const table = make('table', { width: '100%' }, make('colgroup', null, ...columns), body);
  if (attr(find(node, 'tblPr'), 'firstRow') === '1') table.className = 'slide-table-head';
  return table;
}

async function shapes(tree, part, target, group, background) {
  for (let node of tree?.children ?? []) {
    if (node.localName === 'AlternateContent') node = find(node, 'Fallback')?.firstElementChild ?? find(node, 'Choice')?.firstElementChild ?? node;
    const parent = inherited(node, part);
    // Empty boxes such as "Click to add title" belong to the layout, not to the slide.
    if (background && parent.kind) continue;
    if (node.localName === 'grpSp') {
      const transform = find(node, 'grpSpPr', 'xfrm');
      const area = box(transform);
      const inner = { x: Number(attr(find(transform, 'chOff'), 'x') ?? 0), y: Number(attr(find(transform, 'chOff'), 'y') ?? 0) };
      const scaleX = area ? (area.width / (Number(attr(find(transform, 'chExt'), 'cx')) || area.width || 1)) * group.scaleX : group.scaleX;
      const scaleY = area ? (area.height / (Number(attr(find(transform, 'chExt'), 'cy')) || area.height || 1)) * group.scaleY : group.scaleY;
      await shapes(node, part, target, area ? {
        ...inner, scaleX, scaleY,
        left: (area.x - group.x) * group.scaleX + group.left, top: (area.y - group.y) * group.scaleY + group.top,
      } : group, background);
      continue;
    }
    const properties = find(node, 'spPr');
    const area = [properties, ...parent.sources.map((source) => find(source, 'spPr'))].map((item) => box(find(item, 'xfrm'))).find(Boolean);
    if (node.localName === 'sp' || node.localName === 'cxnSp') {
      const reference = colorOf(find(node, 'style', 'fillRef'), part.theme);
      const fill = await fillOf(properties, part);
      const line = find(properties, 'ln');
      const lineColor = find(line, 'noFill') ? null : colorOf(find(line, 'solidFill'), part.theme) ?? colorOf(find(node, 'style', 'lnRef'), part.theme);
      const element = make('div', !fill.background && !find(properties, 'noFill') && reference && node.localName === 'sp' ? { background: reference } : fill);
      if (lineColor) element.style.border = `${Math.max(1, Number(attr(line, 'w') ?? PIXEL) / PIXEL)}px solid ${lineColor}`;
      const form = attr(find(properties, 'prstGeom'), 'prst');
      if (form === 'ellipse') element.style.borderRadius = '50%';
      if (form === 'roundRect') element.style.borderRadius = '10px';
      place(element, area, group);
      const body = find(node, 'txBody');
      if (body) {
        element.append(text(body, part, parent, colorOf(find(node, 'style', 'fontRef'), part.theme)));
      }
      target.append(element);
    } else if (node.localName === 'pic') {
      const picture = find(node, 'blipFill', 'blip');
      const url = await pictureUrl(part, part.relations.get(attr(picture, 'embed'))?.target);
      const crop = find(node, 'blipFill', 'srcRect');
      const cut = (side) => Number(attr(crop, side) ?? 0) / 100000;
      const element = make('div', { overflow: 'hidden' });
      if (url) {
        const across = 1 - cut('l') - cut('r') || 1;
        const down = 1 - cut('t') - cut('b') || 1;
        const image = make('img', {
          position: 'absolute', width: `${100 / across}%`, height: `${100 / down}%`,
          left: `${(-cut('l') / across) * 100}%`, top: `${(-cut('t') / down) * 100}%`,
        });
        image.alt = attr(deep(node, 'cNvPr'), 'descr') ?? '';
        image.src = url;
        element.append(image);
      } else element.append(placeholder(part.labels.picture));
      place(element, area, group);
      target.append(element);
    } else if (node.localName === 'graphicFrame') {
      const table = deep(node, 'tbl');
      const element = make('div', null, table ? await shapeTable(table, part) : placeholder(part.labels.chart));
      place(element, box(find(node, 'xfrm')), group);
      target.append(element);
    }
  }
}

export default async function renderSlides(context) {
  const { archive } = context;
  const name = [...(await archive.relations('')).values()].find(({ type }) => type === 'officeDocument')?.target ?? 'ppt/presentation.xml';
  const presentation = await archive.xml(name);
  const relations = await archive.relations(name);
  const width = Number(attr(find(presentation, 'sldSz'), 'cx') ?? 9144000);
  const height = Number(attr(find(presentation, 'sldSz'), 'cy') ?? 6858000);
  const parts = new Map();

  async function load(target) {
    if (!parts.has(target)) {
      const links = await archive.relations(target);
      const linked = (type) => [...links.values()].find((link) => link.type === type)?.target;
      parts.set(target, { root: await archive.xml(target), relations: links, linked });
    }
    return parts.get(target);
  }

  const column = make('div', { width: `${width / PIXEL}px` });
  column.className = 'slides';
  for (const node of kids(find(presentation, 'sldIdLst'), 'sldId')) {
    const target = relations.get(node.getAttribute('r:id'))?.target;
    const slide = target && await load(target);
    if (!slide?.root || attr(slide.root, 'show') === '0') continue;
    const layout = await load(slide.linked('slideLayout'));
    const master = await load(layout.linked('slideMaster'));
    const theme = readTheme(await archive.xml(master.linked('theme')));
    const colorMap = find(master.root, 'clrMap');
    theme.map = Object.fromEntries([...(colorMap?.attributes ?? [])].map(({ localName, value }) => [localName, value]));
    const tree = (part) => find(part.root, 'cSld', 'spTree');
    const shared = { ...context, theme, textStyles: find(master.root, 'txStyles') };
    const page = make('div', {
      width: `${width / PIXEL}px`, height: `${height / PIXEL}px`, color: theme.dk1 ?? '#000000', background: '#ffffff',
    });
    page.className = 'slide';
    for (const part of [master, layout, slide]) {
      const background = find(part.root, 'cSld', 'bg');
      const properties = find(background, 'bgPr');
      const fill = properties
        ? await fillOf(properties, { ...shared, relations: part.relations })
        : { background: colorOf(find(background, 'bgRef'), theme) };
      if (background && fill.background) page.style.background = fill.background;
    }
    const whole = { x: 0, y: 0, left: 0, top: 0, scaleX: 1, scaleY: 1 };
    const showMaster = attr(slide.root, 'showMasterSp') !== '0';
    if (showMaster && attr(layout.root, 'showMasterSp') !== '0') {
      await shapes(tree(master), { ...shared, relations: master.relations, parents: [tree(master)] }, page, whole, true);
    }
    if (showMaster) await shapes(tree(layout), { ...shared, relations: layout.relations, parents: [tree(master)] }, page, whole, true);
    await shapes(tree(slide), { ...shared, relations: slide.relations, parents: [tree(layout), tree(master)] }, page, whole, false);
    column.append(page);
  }
  return [{ content: column, naturalWidth: width / PIXEL }];
}
