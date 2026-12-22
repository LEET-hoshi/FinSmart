import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, readFile, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { parseDeposits, update } from './update-banki-deposits.mjs';

const deposit = {
  id: 123, product_url: '/products/deposits/deposit/123/', bank_name: 'Банк',
  product_name: 'Вклад', currency_code: 'RUB', is_saving_account: false,
  rate_min: '10,5', rate_max: 12, rates_extremum: { min_rate: 11, max_rate: 12.5 },
  is_efficient_rate_actual: true, efficient_rate: 12.5,
  amount_from: 50000, amount_to: null, period_from: 90, period_to: 180,
};

function page(...rows) {
  const data = { defaultOffersResults: { results: [{ deposit_result_rows: rows }] } };
  return '<div data-module-options="' + JSON.stringify(data).replaceAll('"', '&quot;') + '"></div>';
}

test('Три выборки, повтор вклада и сбой последней страницы', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'banki-'));
  t.after(() => rm(dir, { recursive: true, force: true }));
  const output = join(dir, 'deposits.json');
  const calls = [];
  const load = url => {
    const n = Number(new URL(url).searchParams.get('page') ?? 1);
    calls.push(n);
    if (n === 1) return page(deposit).replace('{',
      '{&quot;showMoreButton&quot;:true,&quot;defaultFormData&quot;:{&quot;city&quot;:&quot;ekaterinburg&quot;},');
    const row = { ...deposit, id: n, product_url: '/products/deposits/deposit/' + n + '/' };
    return JSON.stringify({ page: n, total: 60, per_page: 10,
      grouped_table: [{ id: n, deposit_result_rows: [deposit, row] }] });
  };
  assert.equal((await update({ output, load })).count, 3);
  assert.deepEqual(calls, [1, 2, 3]);
  const before = await readFile(output, 'utf8');
  await assert.rejects(update({ output, force: true, load: url =>
    new URL(url).searchParams.get('page') === '3' ? '{}' : load(url) }));
  assert.equal(await readFile(output, 'utf8'), before);
});

test('Вклады: отдельные ставки, срок, сумма и ссылка', () => {
  const [item] = parseDeposits(page(deposit));
  assert.deepEqual(item.ratePercent, { min: 10.5, max: 12 });
  assert.deepEqual(item.catalogueRatePercent, { min: 11, max: 12.5 });
  assert.equal(item.effectiveRatePercent, 12.5);
  assert.deepEqual(item.amount, { min: 50000, max: null });
  assert.deepEqual(item.termDays, { min: 90, max: 180 });
  assert.equal(item.url, 'https://www.banki.ru/products/deposits/deposit/123/');
});

test('Вклады: исключаются накопительные счета и повторы', () => {
  const rows = parseDeposits(page(deposit, deposit, { is_saving_account: true }));
  assert.deepEqual(rows.map(x => x.sourceId), ['banki-123']);
  assert.throws(() => parseDeposits(page(deposit, { ...deposit, rate_max: 13 })));
});

test('Вклады: отклоняются неверные условия и посторонние ссылки', () => {
  for (const change of [{ rate_min: null }, { rate_max: 9 }, { amount_from: '' },
    { period_from: -1 }, { product_url: 'https://example.org/' }]) {
    assert.throws(() => parseDeposits(page({ ...deposit, ...change })));
  }
});

test('Вклады: кэш, обновление и сохранность файла при сбоях', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'deposits-'));
  t.after(() => rm(dir, { recursive: true, force: true }));
  const output = join(dir, 'deposits.json');
  await update({ output, load: () => page(deposit) });
  assert.equal((await update({ output, load: () => assert.fail() })).cached, true);
  await update({ output, force: true, load: () => page({ ...deposit, rate_max: 13 }) });
  const before = await readFile(output, 'utf8');
  assert.equal(JSON.parse(before)[0].ratePercent.max, 13);
  for (const load of [() => page(), () => 'Ошибка', () => { throw Error('timeout'); },
    () => page(deposit, { ...deposit, rate_min: null })]) {
    await assert.rejects(update({ output, force: true, load }));
    assert.equal(await readFile(output, 'utf8'), before);
  }
});
