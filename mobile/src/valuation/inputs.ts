export interface ValuationInputs {
  readonly methodVersion: 'FCFE_DCF_V1';
  readonly valuationDate: string;
  readonly baseFcfe: {
    readonly amount: string;
    readonly unit: 'USD';
    readonly periodEnds: readonly [string, string, string];
  };
  readonly sharesOutstanding: {
    readonly amount: string;
    readonly unit: 'shares';
    readonly asOf: string;
    readonly basis: 'COMMON_POINT_IN_TIME';
  };
}

interface Reason {
  code: string;
  message: string;
}

export type ValuationInputResult =
  | { status: 'ready'; inputs: ValuationInputs }
  | { status: 'unavailable'; reasons: readonly Reason[] }
  | { status: 'invalid'; reason: Reason };

const plainDecimal = /^-?(?:0|[1-9][0-9]*)(?:\.[0-9]+)?$/;
const positiveInteger = /^[1-9][0-9]*$/;
const millisecondsPerDay = 86_400_000;

export function isPlainDecimal(value: unknown): value is string {
  return typeof value === 'string' && value.trim() === value && plainDecimal.test(value);
}

function record(value: unknown): Record<string, unknown> | undefined {
  if (typeof value === 'object' && value !== null && !Array.isArray(value)) {
    return value as Record<string, unknown>;
  }
}

function isReason(value: unknown): value is Reason {
  const reason = record(value);
  return typeof reason?.code === 'string' && typeof reason.message === 'string';
}

function isCalendarDate(value: unknown): value is string {
  if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(value) || value.length !== 10) {
    return false;
  }
  const date = new Date(value);
  return Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === value;
}

function invalid(code: string, message: string): ValuationInputResult {
  return { status: 'invalid', reason: { code, message } };
}

/** Reads only the valuation fields, leaving the rest of the financials response to the API client. */
export function readValuationInputs(response: unknown): ValuationInputResult {
  const financials = record(response);
  const eligibility = record(financials?.valuationEligibility);
  const reasons = eligibility?.reasons;
  if (eligibility?.supported === false && financials?.valuationInputs === null &&
      Array.isArray(reasons) && reasons.every(isReason)) {
    return { status: 'unavailable', reasons };
  }
  if (eligibility?.supported !== true) {
    return invalid('INVALID_ELIGIBILITY', 'The response has inconsistent valuation eligibility fields.');
  }

  const inputs = record(financials?.valuationInputs);
  if (inputs?.methodVersion !== 'FCFE_DCF_V1') {
    return invalid('INVALID_METHOD', 'The response must supply FCFE_DCF_V1 inputs.');
  }
  const { valuationDate } = inputs;
  if (!isCalendarDate(valuationDate) || valuationDate !== financials?.asOf) {
    return invalid('INVALID_VALUATION_DATE', 'The valuation date must match the financials date.');
  }

  const base = record(inputs.baseFcfe);
  if (base?.unit !== 'USD' || !isPlainDecimal(base.amount) ||
      base.amount.startsWith('-') || !/[1-9]/.test(base.amount)) {
    return invalid('INVALID_BASE_FCFE', 'Base FCFE must be a positive USD decimal string.');
  }
  const periods = base.periodEnds;
  const [first, second, third] = Array.isArray(periods) ? periods : [];
  if (!Array.isArray(periods) || periods.length !== 3 || !isCalendarDate(first) ||
      !isCalendarDate(second) || !isCalendarDate(third) ||
      first >= second || second >= third || third > valuationDate) {
    return invalid('INVALID_BASE_PERIODS', 'Three ascending base period dates are required.');
  }

  const shares = record(inputs.sharesOutstanding);
  if (shares?.unit !== 'shares' || shares.basis !== 'COMMON_POINT_IN_TIME' ||
      !isPlainDecimal(shares.amount) || !positiveInteger.test(shares.amount) ||
      !isCalendarDate(shares.asOf)) {
    return invalid('INVALID_SHARES', 'Positive whole shares on a dated point-in-time common basis are required.');
  }
  const age = (Date.parse(valuationDate) - Date.parse(shares.asOf)) / millisecondsPerDay;
  if (age < 0 || age > 180) {
    return invalid('INVALID_SHARE_DATE', 'Shares must be dated within 180 days on or before the valuation date.');
  }

  return {
    status: 'ready',
    inputs: {
      methodVersion: inputs.methodVersion,
      valuationDate,
      baseFcfe: { amount: base.amount, unit: base.unit, periodEnds: [first, second, third] },
      sharesOutstanding: { amount: shares.amount, unit: shares.unit, asOf: shares.asOf, basis: shares.basis },
    },
  };
}
