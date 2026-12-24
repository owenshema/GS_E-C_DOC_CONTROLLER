import { attr, deep, find, hex, kids, make, readTheme, tint } from './dom';

const MAX_ROWS = 1000;
const MAX_COLUMNS = 60;
const BUILT_IN_FORMATS = {
  1: '0', 2: '0.00', 3: '#,##0', 4: '#,##0.00', 9: '0%', 10: '0.00%', 11: '0.00E+00', 14: 'yyyy-mm-dd', 15: 'd-mmm-yy',
  16: 'd-mmm', 17: 'mmm-yy', 18: 'h:mm', 19: 'h:mm:ss', 20: 'h:mm', 21: 'h:mm:ss', 22: 'yyyy-mm-dd h:mm',
  37: '#,##0', 38: '#,##0', 39: '#,##0.00', 40: '#,##0.00', 41: '#,##0', 42: '#,##0', 43: '#,##0.00', 44: '#,##0.00',
  45: 'mm:ss', 46: 'h:mm:ss', 47: 'mm:ss',
};

function columnName(index) {
  let name = '';
  for (let rest = index + 1; rest > 0; rest = Math.floor((rest - 1) / 26)) {
    name = String.fromCharCode(65 + ((rest - 1) % 26)) + name;
  }
  return name;
}

function position(reference) {
  const [, letters, digits] = /^\$?([A-Z]+)\$?(\d+)$/.exec(reference) ?? [];
  if (!letters) return null;
  return {
    column: [...letters].reduce((total, letter) => total * 26 + letter.charCodeAt(0) - 64, 0) - 1,
    row: Number(digits) - 1,
  };
}

function formatDateNumber(value, format, from1904) {
  const date = new Date(Math.round((value - (from1904 ? 24107 : 25569)) * 86400000));
  if (Number.isNaN(date.getTime())) return String(value);
  const iso = date.toISOString();
  const parts = [];
  if (/[yd]/i.test(format) || /mmm/i.test(format)) parts.push(iso.slice(0, 10));
  if (/[hs]/i.test(format)) parts.push(iso.slice(11, /s/i.test(format) ? 19 : 16));
  return parts.join(' ') || iso.slice(0, 10);
}

/** Shows a number the way Excel does, for the usual kinds of number, percentage, currency and date. */
function formatValue(value, code, from1904) {
  if (!code || code === 'General' || code === '@') return String(Number(value.toPrecision(11)));
  const sections = code.split(';');
  const negative = value < 0 && sections.length > 1 && sections[1];
  const format = value === 0 && sections[2] ? sections[2] : negative ? sections[1] : sections[0];
  const currency = /\[\$([^\]-]*)/.exec(format)?.[1] ?? '';
  const cleaned = format.replace(/\[[^\]]*\]/g, currency).replace(/[_*]./g, '');
  const bare = cleaned.replace(/"[^"]*"|\\./g, '');
  if (/[ymdhs]/i.test(bare)) return formatDateNumber(value, bare, from1904);
  const pattern = /[#0?][#0?,.]*/.exec(bare)?.[0];
  if (!pattern) return cleaned.replace(/["\\]/g, '');
  if (/E[+-]/i.test(bare)) return value.toExponential(2).toUpperCase();
  const decimals = (pattern.split('.')[1] ?? '').replace(/[^#0?]/g, '');
  const amount = (/%/.test(bare) ? value * 100 : value) / (/,+$/.test(pattern) ? 1000 ** /,+$/.exec(pattern)[0].length : 1);
  const digits = (negative ? Math.abs(amount) : amount).toLocaleString('en-US', {
    minimumFractionDigits: (decimals.match(/0/g) ?? []).length,
    maximumFractionDigits: decimals.length,
    minimumIntegerDigits: Math.max(1, (pattern.split('.')[0].match(/0/g) ?? []).length),
    useGrouping: /[#0?],[#0?]/.test(pattern),
  });
  let placed = false;
  return cleaned.replace(/"([^"]*)"|\\(.)|[#0?][#0?,.]*/g, (match, quoted, escaped) => {
    if (quoted !== undefined || escaped !== undefined) return quoted ?? escaped;
    if (placed) return '';
    placed = true;
    return digits;
  }).trim();
}

function readStyles(root, theme) {
  const color = (node) => tint(
    hex(attr(node, 'rgb')?.slice(-6)) ?? theme[attr(node, 'theme')] ?? null,
    Number(attr(node, 'tint') ?? 0),
  );
  const formats = new Map(kids(find(root, 'numFmts'), 'numFmt').map((node) => [attr(node, 'numFmtId'), attr(node, 'formatCode')]));
  const fonts = kids(find(root, 'fonts'), 'font').map((node) => ({
    fontWeight: find(node, 'b') ? '700' : '',
    fontStyle: find(node, 'i') ? 'italic' : '',
    textDecoration: find(node, 'u') ? 'underline' : '',
    color: color(find(node, 'color')) ?? '',
    fontSize: attr(find(node, 'sz'), 'val') ? `${(Number(attr(find(node, 'sz'), 'val')) * 4) / 3}px` : '',
  }));
  const fills = kids(find(root, 'fills'), 'fill').map((node) => (
    attr(find(node, 'patternFill'), 'patternType') === 'solid' ? color(find(node, 'patternFill', 'fgColor')) ?? '' : ''
  ));
  return kids(find(root, 'cellXfs'), 'xf').map((node) => {
    const align = find(node, 'alignment');
    const horizontal = attr(align, 'horizontal');
    const id = attr(node, 'numFmtId');
    return {
      format: formats.get(id) ?? BUILT_IN_FORMATS[id],
      css: {
        ...fonts[attr(node, 'fontId')],
        backgroundColor: fills[attr(node, 'fillId')] ?? '',
        textAlign: ['left', 'center', 'right'].includes(horizontal) ? horizontal : horizontal === 'centerContinuous' ? 'center' : '',
        whiteSpace: attr(align, 'wrapText') === '1' ? 'pre-wrap' : '',
      },
    };
  });
}

/** Text without the pronunciation notes that Asian versions of Excel can add. */
function richText(node) {
  return [...kids(node, 't'), ...kids(node, 'r').map((run) => find(run, 't'))].map((text) => text?.textContent ?? '').join('');
}

export function renderGrid({ rows, columns, cell, widths = [], labels, truncated }) {
  const head = make('tr', null, make('th'));
  const group = make('colgroup', null, make('col', { width: '46px' }));
  for (let column = 0; column < columns; column += 1) {
    head.append(make('th', null, columnName(column)));
    group.append(make('col', { width: `${widths[column] ?? 90}px` }));
  }
  const body = make('tbody');
  rows.forEach((row) => {
    const line = make('tr', null, make('th', null, String(row + 1)));
    for (let column = 0; column < columns; column += 1) {
      const node = cell(row, column);
      if (node) line.append(node);
    }
    body.append(line);
  });
  const total = Array.from({ length: columns }, (_, column) => widths[column] ?? 90).reduce((sum, width) => sum + width, 46);
  const table = make('table', { width: `${total}px` }, group, make('thead', null, head), body);
  table.className = 'sheet-grid';
  const box = make('div', null, table);
  box.className = 'sheet-scroll';
  return make('div', null, truncated ? make('p', null, labels.truncated) : null, box);
}

async function renderSheet(root, { strings, styles, from1904, labels }) {
  const cells = new Map();
  const hiddenRows = new Set();
  let lastRow = -1;
  let lastColumn = -1;
  let truncated = false;
  let nextRow = 0;
  for (const rowNode of kids(find(root, 'sheetData'), 'row')) {
    const row = Number(attr(rowNode, 'r') ?? nextRow + 1) - 1;
    nextRow = row + 1;
    if (attr(rowNode, 'hidden') === '1') hiddenRows.add(row);
    let nextColumn = 0;
    for (const node of kids(rowNode, 'c')) {
      const column = position(attr(node, 'r') ?? '')?.column ?? nextColumn;
      nextColumn = column + 1;
      const raw = find(node, 'v')?.textContent;
      const kind = attr(node, 't');
      const style = styles[attr(node, 's') ?? 0];
      let text = raw ?? '';
      let number = false;
      if (kind === 's') text = strings[raw] ?? '';
      else if (kind === 'inlineStr') text = richText(find(node, 'is'));
      else if (kind === 'b') text = raw === '1' ? 'TRUE' : 'FALSE';
      else if (raw !== undefined && kind !== 'str' && kind !== 'e' && kind !== 'd') {
        text = formatValue(Number(raw), style?.format, from1904);
        number = true;
      }
      const filled = Boolean(style?.css.backgroundColor);
      if (!text && !filled) continue;
      if (row >= MAX_ROWS || column >= MAX_COLUMNS) {
        if (text) truncated = true;
        continue;
      }
      cells.set(`${row}:${column}`, { text, number, css: style?.css });
      lastRow = Math.max(lastRow, row);
      lastColumn = Math.max(lastColumn, column);
    }
  }
  if (lastRow < 0) return make('p', null, labels.emptySheet);

  const merged = new Map();
  for (const node of kids(find(root, 'mergeCells'), 'mergeCell')) {
    const [start, end] = (attr(node, 'ref') ?? '').split(':').map(position);
    if (!start || !end) continue;
    const bottom = Math.min(end.row, lastRow);
    const right = Math.min(end.column, lastColumn);
    for (let row = start.row; row <= bottom; row += 1) {
      for (let column = start.column; column <= right; column += 1) merged.set(`${row}:${column}`, null);
    }
    let height = 0;
    for (let row = start.row; row <= bottom; row += 1) if (!hiddenRows.has(row)) height += 1;
    merged.set(`${start.row}:${start.column}`, { rows: height, columns: right - start.column + 1 });
  }

  const widths = [];
  for (const node of kids(find(root, 'cols'), 'col')) {
    const width = attr(node, 'hidden') === '1' ? 0 : Math.round(Number(attr(node, 'width') ?? 11) * 7 + 5);
    const end = Math.min(Number(attr(node, 'max')), lastColumn + 1);
    for (let column = Number(attr(node, 'min')) - 1; column < end; column += 1) widths[column] = width;
  }

  return renderGrid({
    rows: Array.from({ length: lastRow + 1 }, (_, row) => row).filter((row) => !hiddenRows.has(row)),
    columns: lastColumn + 1,
    widths,
    labels,
    truncated,
    cell(row, column) {
      const key = `${row}:${column}`;
      const span = merged.get(key);
      if (span === null) return null;
      const value = cells.get(key);
      const node = make('td', value?.css, value?.text);
      if (value?.number && !node.style.textAlign) node.style.textAlign = 'right';
      if (span) {
        node.rowSpan = Math.max(1, span.rows);
        node.colSpan = Math.max(1, span.columns);
      }
      return node;
    },
  });
}

export default async function renderWorkbook({ archive, labels }) {
  const name = [...(await archive.relations('')).values()].find(({ type }) => type === 'officeDocument')?.target ?? 'xl/workbook.xml';
  const workbook = await archive.xml(name);
  const relations = await archive.relations(name);
  const related = async (type) => archive.xml([...relations.values()].find((relation) => relation.type === type)?.target);
  const shared = {
    labels,
    strings: kids(await related('sharedStrings'), 'si').map(richText),
    styles: readStyles(await related('styles'), readTheme(await related('theme'))),
    from1904: ['1', 'true'].includes(attr(find(workbook, 'workbookPr'), 'date1904')),
  };
  const sheets = [];
  for (const node of kids(find(workbook, 'sheets'), 'sheet')) {
    const relation = relations.get(node.getAttribute('r:id') ?? attr(node, 'id'));
    if (attr(node, 'state') && attr(node, 'state') !== 'visible') continue;
    const root = relation && await archive.xml(relation.target);
    if (!root) continue;
    const content = relation.type === 'worksheet' ? await renderSheet(root, shared) : make('p', null, labels.chart);
    if (deep(root, 'drawing') && relation.type === 'worksheet') content.append(make('p', null, labels.sheetDrawings));
    sheets.push({ title: attr(node, 'name'), content });
  }
  return sheets;
}

function splitDelimited(text, separator) {
  const rows = [[]];
  const cells = /("(?:[^"]|"")*"|[^\r\n]*?)(\r\n|\n|\r|$|SEPARATOR)/.source.replace('SEPARATOR', separator === '\t' ? '\\t' : separator);
  const pattern = new RegExp(cells, 'y');
  while (pattern.lastIndex < text.length && rows.length <= MAX_ROWS + 1) {
    const match = pattern.exec(text);
    if (!match) return null;
    const value = match[1].startsWith('"') ? match[1].slice(1, -1).replaceAll('""', '"') : match[1];
    rows[rows.length - 1].push(value);
    if (match[2] !== separator) rows.push([]);
  }
  if (!rows[rows.length - 1].length) rows.pop();
  return rows;
}

/** Shows a CSV file as a table, or returns null when it is not laid out like one. */
export function renderDelimited(text, separator, labels) {
  const all = splitDelimited(text, separator);
  if (!all?.length) return null;
  const rows = all.slice(0, MAX_ROWS);
  const widest = Math.max(...rows.map((row) => row.length));
  return renderGrid({
    rows: rows.map((_, row) => row),
    columns: Math.min(widest, MAX_COLUMNS),
    widths: Array.from({ length: Math.min(widest, MAX_COLUMNS) }, (_, column) => (
      Math.min(320, Math.max(70, ...rows.slice(0, 100).map((row) => (row[column] ?? '').length * 8 + 18)))
    )),
    labels,
    truncated: all.length > MAX_ROWS || widest > MAX_COLUMNS,
    cell: (row, column) => make('td', null, rows[row][column] ?? ''),
  });
}
