import { mkdir, readFile, rename, rm, writeFile } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { randomUUID } from 'node:crypto';

const page = 'https://www.banki.ru/products/deposits/';
const script = fileURLToPath(import.meta.url);
const destination = resolve(dirname(script), '../build/generated/deposits/deposits.json');

function number(value, min = 0) {
  const result = typeof value === 'string' && /^\d+(?:[.,]\d+)?$/.test(value)
    ? Number(value.replace(',', '.')) : value;
  if (!Number.isFinite(result) || result < min) throw Error('Некорректное число в каталоге');
  return result;
}

function range(from, to, min, optionalEnd = false) {
  const low = number(from, min);
  const high = optionalEnd && to == null ? null : number(to, low);
  return { min: low, max: high };
}

function normalize(row, checkedAt) {
  const path = '/products/deposits/deposit/' + row.id + '/';
  if (!/^[1-9]\d*$/.test(row.id) || row.product_url !== path ||
      !row.bank_name?.trim() || !row.product_name?.trim() ||
      !/^[A-Z]{3}$/.test(row.currency_code ?? '') || row.is_saving_account !== false) {
    throw Error('Не удалось проверить карточку вклада ' + row.id);
  }
  const limits = row.rates_extremum;
  return {
    sourceId: 'banki-' + row.id,
    bank: row.bank_name.trim(),
    title: row.product_name.trim(),
    currency: row.currency_code,
    ratePercent: range(row.rate_min, row.rate_max, 0),
    catalogueRatePercent: range(limits.min_rate, limits.max_rate, 0),
    effectiveRatePercent: row.is_efficient_rate_actual ? number(row.efficient_rate) : null,
    termDays: range(row.period_from, row.period_to, 1),
    amount: range(row.amount_from, row.amount_to, 0, true),
    url: new URL(path, page).href,
    checkedAt,
  };
}

function catalog(html) {
  for (const [, , raw] of html.matchAll(/\bdata-module-options\s*=\s*(["'])(.*?)\1/gs)) {
    if (!raw.includes('defaultOffersResults')) continue;
    const data = JSON.parse(raw.replace(/&(?:quot|#34);/g, '"').replaceAll('&amp;', '&'));
    return data;
  }
  throw Error('Не найдены вклады на странице Банки.ру');
}

function parseGroups(groups, checkedAt) {
  const deposits = new Map();
for (const group of groups) {
    for (const row of group.deposit_result_rows) {
      if (row.is_saving_account === true) continue;
      const item = normalize(row, checkedAt);
      const previous = deposits.get(item.sourceId);
      if (previous && JSON.stringify(previous) !== JSON.stringify(item)) {
        throw Error('Разные условия у одного вклада ' + item.sourceId);
      }
      deposits.set(item.sourceId, item);
    }
    }
  if (!deposits.size) throw Error('Не найдены вклады. Проверьте доступность и разметку Банки.ру');
  return [...deposits.values()];
}

export function parseDeposits(html, checkedAt = new Date().toISOString()) {
  return parseGroups(catalog(html).defaultOffersResults.results, checkedAt);
}

async function download(url) {
  const response = await fetch(url, { signal: AbortSignal.timeout(30000), redirect: 'error' });
  if (!response.ok) throw Error('Банки.ру ответил HTTP ' + response.status);
  return response.text();
}

async function batches(load) {
  const first = catalog(await load(page));
  const groups = [...first.defaultOffersResults.results];
  const checkedAt = new Date().toISOString();
  if (!first.showMoreButton) return parseGroups(groups, checkedAt);
  if (!groups.length) throw Error('Пустая первая выборка');
  const form = first.defaultFormData;
  if (!/^[a-z0-9-]+$/.test(form.city ?? '')) throw Error('Не определён город');
  const seen = new Set(groups.map(g => g.id));
  for (let n = 2; n <= 3; n++) {
    const url = new URL('/products/deposits/api/group/' + form.city + '/', page);
    const params = { ...form, ...first.defaultSort, pageMarketPlace: n, page: n, is_main_page: 1 };
    for (const [key, value] of Object.entries(params)) {
      if (Array.isArray(value)) {
        for (const part of value) url.searchParams.append(key + '[]', part);
      } else url.searchParams.set(key, value);
    }
    const data = JSON.parse(await load(url.href));
    const next = data.grouped_table;
    if (Number(data.page) !== n || !next?.some(g => !seen.has(g.id))) {
      throw Error('Пустая или повторная выборка ' + n);
    }
    parseGroups(next, checkedAt);
    for (const group of next) seen.add(group.id);
    groups.push(...next);
    if (n * data.per_page >= data.total) break;
  }
  return parseGroups(groups, checkedAt);
}

export async function update({ output = destination, force = false, load = download } = {}) {
  if (!force) {
    try {
      const cached = JSON.parse(await readFile(output, 'utf8'));
      const age = Date.now() - Date.parse(cached[0]?.checkedAt);
      if (Array.isArray(cached) && age >= 0 && age < 86400000) {
        return { count: cached.length, cached: true, output };
      }
    } catch (error) {
      if (error.code !== 'ENOENT' && !(error instanceof SyntaxError)) throw error;
    }
  }
  const items = await batches(load);
  await mkdir(dirname(output), { recursive: true });
  const temp = output + '.' + randomUUID() + '.tmp';
  try {
    await writeFile(temp, JSON.stringify(items, null, 2) + '\n', { flag: 'wx' });
    await rename(temp, output);
  } finally {
    await rm(temp, { force: true });
  }
  return { count: items.length, cached: false, output };
}

if (process.argv[1] && resolve(process.argv[1]) === script) {
  try {
    const result = await update({ force: process.argv.includes('--force') });
    console.log(result.cached ? 'В сохранённом каталоге вкладов' : 'Загружено вкладов', result.count);
    console.log(result.output);
  } catch (error) {
    console.error('Каталог не обновлён.', error.cause?.message ?? error.message);
    process.exitCode = 1;
  }
}
