const rawRunId = process.env.E2E_RUN_ID || String(Date.now()).slice(-6);

export const RUN_ID = rawRunId;

export function uniqueCode(prefix: string): string {
  return `${prefix}-${RUN_ID}`;
}

export function uniqueName(label: string): string {
  return `${label} ${RUN_ID}`;
}
