import { attr, deep, find, hex, kids, make, pictureUrl, placeholder } from './dom';

const POINT = 4 / 3;
const HIGHLIGHTS = {
  yellow: '#ff0', green: '#0f0', cyan: '#0ff', magenta: '#f0f', blue: '#00f', red: '#f00', darkBlue: '#000080',
  darkCyan: '#008080', darkGreen: '#008000', darkMagenta: '#800080', darkRed: '#800000', darkYellow: '#808000',
  darkGray: '#808080', lightGray: '#c0c0c0', black: '#000', white: '#fff',
};
const ALIGN = { center: 'center', right: 'right', end: 'right', both: 'justify', distribute: 'justify' };

const twips = (value) => `${(Number(value) / 20) * POINT}px`;
const isOn = (node) => node && !['0', 'false', 'none', 'off'].includes(attr(node, 'val'));

function runStyle(properties) {
  const style = {};
  for (const node of properties?.children ?? []) {
    const value = attr(node, 'val');
    if (node.localName === 'b') style.fontWeight = isOn(node) ? '700' : '400';
    if (node.localName === 'i') style.fontStyle = isOn(node) ? 'italic' : 'normal';
    if (node.localName === 'u') style.textDecoration = isOn(node) ? 'underline' : 'none';
    if (node.localName === 'strike' && isOn(node)) style.textDecoration = 'line-through';
    if (node.localName === 'color' && hex(value)) style.color = hex(value);
    if (node.localName === 'sz') style.fontSize = `${(Number(value) / 2) * POINT}px`;
    if (node.localName === 'highlight' && HIGHLIGHTS[value]) style.backgroundColor = HIGHLIGHTS[value];
    if (node.localName === 'shd' && hex(attr(node, 'fill'))) style.backgroundColor = hex(attr(node, 'fill'));
    if (node.localName === 'caps' && isOn(node)) style.textTransform = 'uppercase';
    if (node.localName === 'vertAlign' && value !== 'baseline') {
      style.verticalAlign = value === 'superscript' ? 'super' : 'sub';
      style.fontSize = '0.7em';
    }
    if (node.localName === 'vanish' && isOn(node)) style.display = 'none';
    if (node.localName === 'rFonts') {
      const fonts = [attr(node, 'ascii'), attr(node, 'eastAsia')].filter(Boolean).map((font) => JSON.stringify(font));
      if (fonts.length) style.fontFamily = [...fonts, 'sans-serif'].join(', ');
    }
  }
  return style;
}

function paragraphStyle(properties) {
  const style = {};
  const align = attr(find(properties, 'jc'), 'val');
  if (align) style.textAlign = ALIGN[align] ?? 'left';
  const spacing = find(properties, 'spacing');
  if (attr(spacing, 'before')) style.marginTop = twips(attr(spacing, 'before'));
  if (attr(spacing, 'after')) style.marginBottom = twips(attr(spacing, 'after'));
  const line = Number(attr(spacing, 'line'));
  if (line) style.lineHeight = ['exact', 'atLeast'].includes(attr(spacing, 'lineRule')) ? twips(line) : String((line / 240) * 1.2);
  const indent = find(properties, 'ind');
  const left = attr(indent, 'left') ?? attr(indent, 'start');
  if (left) style.marginLeft = twips(left);
  if (attr(indent, 'right')) style.marginRight = twips(attr(indent, 'right'));
  if (attr(indent, 'firstLine')) style.textIndent = twips(attr(indent, 'firstLine'));
  if (attr(indent, 'hanging')) style.textIndent = `-${twips(attr(indent, 'hanging'))}`;
  if (hex(attr(find(properties, 'shd'), 'fill'))) style.backgroundColor = hex(attr(find(properties, 'shd'), 'fill'));
  return style;
}

function readStyles(root) {
  const nodes = new Map(kids(root, 'style').map((node) => [attr(node, 'styleId'), node]));
  const known = new Map();
  function get(id) {
    if (!nodes.has(id)) return { run: {}, paragraph: {} };
    if (!known.has(id)) {
      known.set(id, { run: {}, paragraph: {} });
      const node = nodes.get(id);
      const base = get(attr(find(node, 'basedOn'), 'val'));
      known.set(id, {
        run: { ...base.run, ...runStyle(find(node, 'rPr')) },
        paragraph: { ...base.paragraph, ...paragraphStyle(find(node, 'pPr')) },
        numbering: find(node, 'pPr', 'numPr') ?? base.numbering,
      });
    }
    return known.get(id);
  }
  const fallback = [...nodes.values()].find((node) => attr(node, 'type') === 'paragraph' && attr(node, 'default') === '1');
  return {
    get,
    normal: attr(fallback, 'styleId'),
    run: runStyle(find(root, 'docDefaults', 'rPrDefault', 'rPr')),
    paragraph: paragraphStyle(find(root, 'docDefaults', 'pPrDefault', 'pPr')),
  };
}

function roman(number) {
  const parts = [[1000, 'm'], [900, 'cm'], [500, 'd'], [400, 'cd'], [100, 'c'], [90, 'xc'], [50, 'l'], [40, 'xl'], [10, 'x'], [9, 'ix'], [5, 'v'], [4, 'iv'], [1, 'i']];
  let rest = number;
  return parts.map(([value, text]) => {
    const count = Math.floor(rest / value);
    rest -= count * value;
    return text.repeat(count);
  }).join('');
}

function formatNumber(number, format) {
  if (format === 'lowerRoman') return roman(number);
  if (format === 'upperRoman') return roman(number).toUpperCase();
  const letter = String.fromCharCode(97 + ((number - 1) % 26)).repeat(Math.floor((number - 1) / 26) + 1);
  if (format === 'lowerLetter') return letter;
  if (format === 'upperLetter') return letter.toUpperCase();
  if (format === 'ganada') return '가나다라마바사아자차카타파하'[(number - 1) % 14];
  return format === 'decimalZero' ? String(number).padStart(2, '0') : String(number);
}

/** Works out the bullets and numbers, which Word files do not contain as text. */
function readNumbering(root) {
  const lists = new Map(kids(root, 'abstractNum').map((node) => [attr(node, 'abstractNumId'), node]));
  const uses = new Map(kids(root, 'num').map((node) => [attr(node, 'numId'), attr(find(node, 'abstractNumId'), 'val')]));
  const counters = new Map();
  return (properties) => {
    const listId = uses.get(attr(find(properties, 'numId'), 'val'));
    const levels = kids(lists.get(listId), 'lvl');
    const depth = Number(attr(find(properties, 'ilvl'), 'val') ?? 0);
    const level = levels[depth];
    if (!level) return null;
    if (!counters.has(listId)) counters.set(listId, []);
    const counts = counters.get(listId);
    const first = (index) => Number(attr(find(levels[index], 'start'), 'val') ?? 1);
    counts[depth] = (counts[depth] ?? first(depth) - 1) + 1;
    counts.length = depth + 1;
    const format = attr(find(level, 'numFmt'), 'val');
    const text = attr(find(level, 'lvlText'), 'val') ?? '';
    return {
      text: format === 'bullet'
        ? (/^[\u2010-\u2bff*o-]$/.test(text) ? text : '•')
        : text.replace(/%(\d)/g, (match, digit) => formatNumber(
          counts[digit - 1] ?? first(digit - 1),
          attr(find(levels[digit - 1], 'numFmt'), 'val'),
        )),
      paragraph: paragraphStyle(find(level, 'pPr')),
    };
  };
}

async function drawing(node, part) {
  const extent = deep(node, 'extent');
  const reference = attr(deep(node, 'blip'), 'embed') ?? attr(deep(node, 'imagedata'), 'id');
  if (reference) {
    const url = await pictureUrl(part, part.relations.get(reference)?.target);
    if (!url) return placeholder(part.labels.picture);
    const image = make('img', { maxWidth: '100%', height: 'auto' });
    if (extent) image.style.width = `${Number(attr(extent, 'cx')) / 9525}px`;
    image.alt = attr(deep(node, 'docPr'), 'descr') ?? '';
    image.src = url;
    return image;
  }
  const text = deep(node, 'txbxContent');
  if (text) {
    const box = make('div', { display: 'inline-block', maxWidth: '100%', padding: '6px 10px', border: '1px solid #ccc', textIndent: '0' });
    if (extent) box.style.width = `${Number(attr(extent, 'cx')) / 9525}px`;
    await blocks(text, part, box);
    return box;
  }
  return deep(node, 'chart') || deep(node, 'relIds') ? placeholder(part.labels.chart) : null;
}

async function run(node, part, inherited) {
  const style = { ...part.styles.get(attr(find(node, 'rPr', 'rStyle'), 'val')).run, ...runStyle(find(node, 'rPr')) };
  const span = make('span', { ...inherited, ...style });
  for (let child of node.children) {
    if (child.localName === 'AlternateContent') child = find(child, 'Choice')?.firstElementChild ?? child;
    if (child.localName === 't') span.append(child.textContent);
    if (child.localName === 'tab') span.append('\u2003');
    if (child.localName === 'noBreakHyphen') span.append('\u2011');
    if (child.localName === 'sym') span.append('•');
    if (child.localName === 'br' || child.localName === 'cr') {
      span.append(attr(child, 'type') === 'page' ? pageBreak() : make('br'));
    }
    if (['drawing', 'pict', 'object'].includes(child.localName)) span.append(await drawing(child, part) ?? '');
  }
  return span;
}

function pageBreak() {
  const line = make('span');
  line.className = 'word-page-break';
  return line;
}

async function runs(node, part, inherited, target) {
  for (const child of node.children) {
    if (child.localName === 'r') target.append(await run(child, part, inherited));
    else if (['hyperlink', 'ins', 'smartTag', 'fldSimple', 'sdt', 'sdtContent', 'moveTo'].includes(child.localName)) {
      await runs(child, part, inherited, target);
    } else if (child.localName === 'oMath' || child.localName === 'oMathPara') {
      target.append([...child.getElementsByTagNameNS('*', 't')].map((text) => text.textContent).join(''));
    }
  }
}

async function paragraph(node, part) {
  const properties = find(node, 'pPr');
  const style = part.styles.get(attr(find(properties, 'pStyle'), 'val') ?? part.styles.normal);
  const list = part.numbering(find(properties, 'numPr') ?? style.numbering);
  const result = make('p', {
    ...part.styles.paragraph, ...style.paragraph, ...list?.paragraph, ...paragraphStyle(properties),
  });
  const inherited = { ...part.styles.run, ...style.run };
  // Also gives an empty paragraph its height.
  if (inherited.fontSize) result.style.fontSize = inherited.fontSize;
  if (list) result.append(make('span', { ...inherited, textDecoration: 'none' }, `${list.text}\u2002`));
  await runs(node, part, inherited, result);
  if (!result.textContent && !result.querySelector('img')) result.append(make('br'));
  return result;
}

async function table(node, part) {
  const body = make('tbody');
  const open = [];
  for (const rowNode of kids(node, 'tr')) {
    const row = make('tr');
    let column = Number(attr(find(rowNode, 'trPr', 'gridBefore'), 'val') ?? 0);
    for (const cellNode of kids(rowNode, 'tc')) {
      const properties = find(cellNode, 'tcPr');
      const span = Number(attr(find(properties, 'gridSpan'), 'val') ?? 1);
      const merge = find(properties, 'vMerge');
      if (merge && attr(merge, 'val') !== 'restart' && open[column]) {
        open[column].rowSpan += 1;
      } else {
        const cell = make('td', { backgroundColor: hex(attr(find(properties, 'shd'), 'fill')) ?? '' });
        cell.colSpan = span;
        const width = find(properties, 'tcW');
        if (attr(width, 'type') === 'dxa') cell.style.width = twips(attr(width, 'w'));
        await blocks(cellNode, part, cell);
        row.append(cell);
        open[column] = merge ? cell : null;
      }
      column += span;
    }
    body.append(row);
  }
  return make('table', null, body);
}

async function blocks(node, part, target) {
  for (const child of node.children) {
    if (child.localName === 'p') target.append(await paragraph(child, part));
    else if (child.localName === 'tbl') target.append(await table(child, part));
    else if (['sdt', 'sdtContent', 'ins', 'customXml'].includes(child.localName)) await blocks(child, part, target);
  }
}

export default async function renderWord(context) {
  const { archive } = context;
  const name = [...(await archive.relations('')).values()].find(({ type }) => type === 'officeDocument')?.target ?? 'word/document.xml';
  const relations = await archive.relations(name);
  const related = async (type) => archive.xml([...relations.values()].find((relation) => relation.type === type)?.target);
  const shared = {
    ...context,
    styles: readStyles(await related('styles')),
    numbering: readNumbering(await related('numbering')),
  };
  const body = find(await archive.xml(name), 'body');
  const section = find(body, 'sectPr') ?? deep(body, 'sectPr');
  const page = make('div', { maxWidth: twips(attr(find(section, 'pgSz'), 'w') ?? 11906) });
  page.className = 'word-page';

  async function edge(kind) {
    const reference = kids(section, `${kind}Reference`).find((node) => attr(node, 'type') === 'default');
    const target = relations.get(attr(reference, 'id'))?.target;
    const root = target && await archive.xml(target);
    if (!root) return;
    const box = make('div');
    box.className = `word-${kind}`;
    await blocks(root, { ...shared, relations: await archive.relations(target) }, box);
    if (box.textContent.trim() || box.querySelector('img')) page.append(box);
  }

  await edge('header');
  await blocks(body, { ...shared, relations }, page);
  await edge('footer');
  return [{ content: page }];
}
