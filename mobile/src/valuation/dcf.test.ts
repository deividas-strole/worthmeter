/// <reference types="node" />
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { calculateScenario, calculateScenarios, createInitialScenarios } from './dcf.ts';
import { readValuationInputs } from './inputs.ts';

// Fictional eligible issuer. Expected values come from a separate 60-digit Python Decimal calculation.
const fixture = {
  asOf: '2026-03-01',
  valuationEligibility: { supported: true, reasons: [] },
  valuationInputs: {
    methodVersion: 'FCFE_DCF_V1',
    valuationDate: '2026-03-01',
    baseFcfe: { amount: '82000000', unit: 'USD', periodEnds: ['2023-12-31', '2024-12-31', '2025-12-31'] },
    sharesOutstanding: { amount: '10000000', unit: 'shares', asOf: '2026-02-01', basis: 'COMMON_POINT_IN_TIME' },
  },
};

function ready(response: unknown = fixture) {
  const result = readValuationInputs(response);
  assert.equal(result.status, 'ready');
  return result.inputs;
}

const initial = createInitialScenarios();

test('produces the approved bear, base and bull estimates and a five-year breakdown', () => {
  const result = calculateScenarios(ready(), initial);
  assert.deepEqual(result.range, { status: 'ordered', low: '83.15', high: '170.45' });
  for (const [name, expected] of [['bear', '83.15'], ['base', '114.47'], ['bull', '170.45']] as const) {
    const scenario = result[name];
    assert.equal(scenario.status, 'calculated');
    assert.equal(scenario.displayValuePerShare, expected);
  }
  assert.equal(result.base.status, 'calculated');
  const base = result.base;
  assert.equal(base.forecast.length, 5);
  assert.equal(base.forecast[0]?.fcfe, '84460000');
  assert.equal(base.forecast[4]?.fcfe, '95060474.0926');
  assert.match(base.forecastPresentValue, /^338059605\.649514749986/);
  assert.match(base.terminalValue, /^1299159812\.598866666666/);
  assert.match(base.terminalPresentValue, /^806676029\.704172384317/);
  assert.match(base.equityValue, /^1144735635\.353687134303/);
});

test('supports zero growth and rounds display cents half up using a closed-form fixture', () => {
  // With constant FCFE, zero terminal growth and a 10% discount rate,
  // the five years and the terminal perpetuity sum to FCFE / 0.10.
  const response = structuredClone(fixture);
  response.valuationInputs.baseFcfe.amount = '2.469';
  response.valuationInputs.sharesOutstanding.amount = '20';
  const result = calculateScenario(ready(response), {
    forecastGrowth: '0', costOfEquity: '10', terminalGrowth: '0',
  });
  assert.equal(result.status, 'calculated');
  assert.ok(result.forecast.every(year => year.fcfe === '2.469'));
  assert.equal(result.equityValue, '24.69');
  assert.equal(result.valuePerShare, '1.2345');
  assert.equal(result.displayValuePerShare, '1.23');

  response.valuationInputs.baseFcfe.amount = '2.47';
  const tie = calculateScenario(ready(response), {
    forecastGrowth: '0', costOfEquity: '10', terminalGrowth: '0',
  });
  assert.equal(tie.status, 'calculated');
  assert.equal(tie.valuePerShare, '1.235');
  assert.equal(tie.displayValuePerShare, '1.24');
});

test('retains exact input digits above the safe integer limit', () => {
  const response = structuredClone(fixture);
  response.valuationInputs.baseFcfe.amount = '9007199254740993';
  response.valuationInputs.sharesOutstanding.amount = '9007199254740992';
  const result = calculateScenario(ready(response), {
    forecastGrowth: '0', costOfEquity: '10', terminalGrowth: '0',
  });
  assert.equal(result.status, 'calculated');
  assert.equal(result.forecast[0]?.fcfe, '9007199254740993');
  assert.match(result.valuePerShare, /^10\.00000000000000111022/);
});

test('enforces inclusive rate bounds and accepts the smallest feasible spread', () => {
  const inputs = ready();
  assert.equal(calculateScenario(inputs, {
    forecastGrowth: '-10', costOfEquity: '6', terminalGrowth: '3',
  }).status, 'calculated');
  assert.equal(calculateScenario(inputs, {
    forecastGrowth: '15', costOfEquity: '25', terminalGrowth: '0',
  }).status, 'calculated');
  for (const [field, amount, code] of [
    ['forecastGrowth', '-10.00000000001', 'INVALID_FORECAST_GROWTH'],
    ['forecastGrowth', '15.01', 'INVALID_FORECAST_GROWTH'],
    ['costOfEquity', '5.99', 'INVALID_COST_OF_EQUITY'],
    ['costOfEquity', '25.01', 'INVALID_COST_OF_EQUITY'],
    ['terminalGrowth', '-0.01', 'INVALID_TERMINAL_GROWTH'],
    ['terminalGrowth', '3.01', 'INVALID_TERMINAL_GROWTH'],
    ['terminalGrowth', 'NaN', 'INVALID_TERMINAL_GROWTH'],
    ['terminalGrowth', 'Infinity', 'INVALID_TERMINAL_GROWTH'],
    ['terminalGrowth', '2e0', 'INVALID_TERMINAL_GROWTH'],
  ] as const) {
    assert.deepEqual(calculateScenario(inputs, { ...initial.base, [field]: amount }), { status: 'invalid', code });
  }
  assert.equal(calculateScenario(inputs, {
    forecastGrowth: '3', costOfEquity: '6', terminalGrowth: '6',
  }).status, 'invalid');
});

test('moves valuation in the expected direction when one assumption changes', () => {
  const inputs = ready();
  const baseline = calculateScenario(inputs, initial.base);
  assert.equal(baseline.status, 'calculated');
  for (const [change, direction] of [
    [{ forecastGrowth: '4' }, 1],
    [{ costOfEquity: '11' }, -1],
    [{ terminalGrowth: '3' }, 1],
  ] as const) {
    const result = calculateScenario(inputs, { ...initial.base, ...change });
    assert.equal(result.status, 'calculated');
    assert.equal(Math.sign(Number(result.valuePerShare) - Number(baseline.valuePerShare)), direction);
  }
});

test('keeps valid estimates when a generated scenario crosses a boundary', () => {
  const result = calculateScenarios(ready(), createInitialScenarios({ ...initial.base, costOfEquity: '6' }));
  assert.equal(result.bear.status, 'calculated');
  assert.equal(result.base.status, 'calculated');
  assert.deepEqual(result.bull, { status: 'invalid', code: 'INVALID_COST_OF_EQUITY' });
  assert.deepEqual(result.range, { status: 'unavailable', reason: 'INVALID_SCENARIO' });
});

test('suppresses a reversed range even when displayed values round to the same cents', () => {
  const response = structuredClone(fixture);
  response.valuationInputs.baseFcfe.amount = '1';
  const result = calculateScenarios(ready(response), { bear: initial.bull, base: initial.base, bull: initial.bear });
  assert.deepEqual(result.range, { status: 'unavailable', reason: 'OUT_OF_ORDER' });
  for (const scenario of [result.bear, result.base, result.bull]) {
    assert.equal(scenario.status, 'calculated');
    assert.equal(scenario.displayValuePerShare, '0.00');
  }
});

test('preserves backend ineligibility and rejects missing or inconsistent inputs', () => {
  const reasons = [{ code: 'UNVERIFIED_LISTING', message: 'Listing coverage has not been verified.' }];
  assert.deepEqual(readValuationInputs({
    valuationEligibility: { supported: false, reasons }, valuationInputs: null,
  }), { status: 'unavailable', reasons });
  assert.equal(readValuationInputs({ ...fixture, valuationInputs: null }).status, 'invalid');
  assert.equal(readValuationInputs({ ...fixture, valuationEligibility: { supported: false, reasons } }).status, 'invalid');

  for (const amount of [null, '0', '-5', ' 1', '1\n', '1e6', '1,000', 82000000]) {
    const response = { ...fixture, valuationInputs: {
      ...fixture.valuationInputs, baseFcfe: { ...fixture.valuationInputs.baseFcfe, amount },
    } };
    assert.equal(readValuationInputs(response).status, 'invalid');
  }
});

test('validates share age, dates, units and share basis', () => {
  const response = structuredClone(fixture);
  const shares = response.valuationInputs.sharesOutstanding;
  shares.asOf = '2025-09-02'; // 180 days before valuation
  assert.equal(readValuationInputs(response).status, 'ready');
  for (const date of ['2025-09-01', '2026-03-02', '2026-02-29']) {
    shares.asOf = date;
    assert.equal(readValuationInputs(response).status, 'invalid');
  }
  shares.asOf = '2026-03-01';
  for (const amount of ['0', '-1', '1.5']) {
    shares.amount = amount;
    assert.equal(readValuationInputs(response).status, 'invalid');
  }
  shares.amount = '10000000';
  shares.basis = 'DILUTED_WEIGHTED_AVERAGE';
  assert.equal(readValuationInputs(response).status, 'invalid');
  shares.basis = 'COMMON_POINT_IN_TIME';
  response.valuationInputs.baseFcfe.unit = 'EUR';
  assert.equal(readValuationInputs(response).status, 'invalid');
});
