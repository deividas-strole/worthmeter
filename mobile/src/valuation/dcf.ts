import Decimal from 'decimal.js';
import { isPlainDecimal, type ValuationInputs } from './inputs.ts';

const CalculationDecimal = Decimal.clone({ precision: 40, rounding: Decimal.ROUND_HALF_UP });
const forecastYears = 5;

/** All assumption strings are in percentage points. */
export interface ScenarioAssumptions {
  readonly forecastGrowth: string;
  readonly costOfEquity: string;
  readonly terminalGrowth: string;
}

export interface ScenarioSet {
  readonly bear: ScenarioAssumptions;
  readonly base: ScenarioAssumptions;
  readonly bull: ScenarioAssumptions;
}

interface ForecastYear {
  year: number;
  fcfe: string;
  presentValue: string;
}

type ScenarioError =
  | 'INVALID_FORECAST_GROWTH'
  | 'INVALID_COST_OF_EQUITY'
  | 'INVALID_TERMINAL_GROWTH'
  | 'INSUFFICIENT_DISCOUNT_SPREAD';

export type ScenarioResult =
  | { status: 'invalid'; code: ScenarioError }
  | {
      status: 'calculated';
      assumptions: ScenarioAssumptions;
      forecast: readonly ForecastYear[];
      forecastPresentValue: string;
      terminalValue: string;
      terminalPresentValue: string;
      equityValue: string;
      valuePerShare: string;
      displayValuePerShare: string;
    };

function rateInBounds(value: string, min: number, max: number): Decimal | undefined {
  if (isPlainDecimal(value)) {
    const rate = new CalculationDecimal(value);
    if (rate.isFinite() && rate.gte(min) && rate.lte(max)) {
      return rate;
    }
  }
}

function offset(value: string, points: number): string {
  // Preserve malformed entries so each scenario can report its validation error.
  return isPlainDecimal(value) ? new CalculationDecimal(value).plus(points).toFixed() : value;
}

export function createInitialScenarios(
  base: ScenarioAssumptions = { forecastGrowth: '3', costOfEquity: '10', terminalGrowth: '2.5' },
): ScenarioSet {
  return {
    bear: {
      forecastGrowth: offset(base.forecastGrowth, -2),
      costOfEquity: offset(base.costOfEquity, 2),
      terminalGrowth: base.terminalGrowth,
    },
    base,
    bull: {
      forecastGrowth: offset(base.forecastGrowth, 2),
      costOfEquity: offset(base.costOfEquity, -2),
      terminalGrowth: base.terminalGrowth,
    },
  };
}

/** Consumes inputs already accepted by readValuationInputs. All values are in USD. */
export function calculateScenario(inputs: ValuationInputs, assumptions: ScenarioAssumptions): ScenarioResult {
  const growthPoints = rateInBounds(assumptions.forecastGrowth, -10, 15);
  if (growthPoints === undefined) {
    return { status: 'invalid', code: 'INVALID_FORECAST_GROWTH' };
  }
  const discountPoints = rateInBounds(assumptions.costOfEquity, 6, 25);
  if (discountPoints === undefined) {
    return { status: 'invalid', code: 'INVALID_COST_OF_EQUITY' };
  }
  const terminalPoints = rateInBounds(assumptions.terminalGrowth, 0, 3);
  if (terminalPoints === undefined) {
    return { status: 'invalid', code: 'INVALID_TERMINAL_GROWTH' };
  }
  const spreadPoints = discountPoints.minus(terminalPoints);
  if (spreadPoints.lt(2)) {
    return { status: 'invalid', code: 'INSUFFICIENT_DISCOUNT_SPREAD' };
  }

  const growthFactor = growthPoints.div(100).plus(1);
  const discountFactor = discountPoints.div(100).plus(1);
  const terminalGrowthFactor = terminalPoints.div(100).plus(1);
  const forecast: ForecastYear[] = [];
  let cashFlow = new CalculationDecimal(inputs.baseFcfe.amount);
  let discountDenominator = new CalculationDecimal(1);
  let forecastPresentValue = new CalculationDecimal(0);
  for (let year = 1; year <= forecastYears; year++) {
    cashFlow = cashFlow.times(growthFactor);
    discountDenominator = discountDenominator.times(discountFactor);
    const presentValue = cashFlow.div(discountDenominator);
    forecastPresentValue = forecastPresentValue.plus(presentValue);
    forecast.push({ year, fcfe: cashFlow.toFixed(), presentValue: presentValue.toFixed() });
  }
  const terminalValue = cashFlow.times(terminalGrowthFactor).div(spreadPoints.div(100));
  const terminalPresentValue = terminalValue.div(discountDenominator);
  const equityValue = forecastPresentValue.plus(terminalPresentValue);
  const valuePerShare = equityValue.div(inputs.sharesOutstanding.amount);

  return {
    status: 'calculated',
    assumptions: { ...assumptions },
    forecast,
    forecastPresentValue: forecastPresentValue.toFixed(),
    terminalValue: terminalValue.toFixed(),
    terminalPresentValue: terminalPresentValue.toFixed(),
    equityValue: equityValue.toFixed(),
    valuePerShare: valuePerShare.toFixed(),
    displayValuePerShare: valuePerShare.toFixed(2, Decimal.ROUND_HALF_UP),
  };
}

type ScenarioRange =
  | { status: 'ordered'; low: string; high: string }
  | { status: 'unavailable'; reason: 'INVALID_SCENARIO' | 'OUT_OF_ORDER' };

export function calculateScenarios(
  inputs: ValuationInputs,
  scenarios: ScenarioSet,
): { bear: ScenarioResult; base: ScenarioResult; bull: ScenarioResult; range: ScenarioRange } {
  const bear = calculateScenario(inputs, scenarios.bear);
  const base = calculateScenario(inputs, scenarios.base);
  const bull = calculateScenario(inputs, scenarios.bull);
  if (bear.status !== 'calculated' || base.status !== 'calculated' || bull.status !== 'calculated') {
    return { bear, base, bull, range: { status: 'unavailable', reason: 'INVALID_SCENARIO' } };
  }
  const baseValue = new CalculationDecimal(base.valuePerShare);
  if (baseValue.lt(bear.valuePerShare) || baseValue.gt(bull.valuePerShare)) {
    return { bear, base, bull, range: { status: 'unavailable', reason: 'OUT_OF_ORDER' } };
  }
  return {
    bear,
    base,
    bull,
    range: { status: 'ordered', low: bear.displayValuePerShare, high: bull.displayValuePerShare },
  };
}
