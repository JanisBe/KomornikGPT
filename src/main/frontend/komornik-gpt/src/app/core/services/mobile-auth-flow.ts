const storageKey = 'komornik.mobile-auth';
const randomValue = /^[A-Za-z0-9_-]{43}$/;
const packageNames = new Set(['com.janis.komornikgpt.android', 'com.janis.komornikgpt.android.debug']);

export interface MobileAuthFlow {
  state: string;
  challenge: string;
  packageName: string;
  expiresAt: number;
}

export function validMobileFlow(flow: MobileAuthFlow): boolean {
  return randomValue.test(flow.state) && randomValue.test(flow.challenge) &&
    packageNames.has(flow.packageName) && flow.expiresAt > Date.now();
}

export function saveMobileFlow(flow: MobileAuthFlow): void {
  sessionStorage.setItem(storageKey, JSON.stringify(flow));
}

export function takeMobileFlow(): MobileAuthFlow | null {
  try {
    const stored = sessionStorage.getItem(storageKey);
    sessionStorage.removeItem(storageKey);
    const flow: MobileAuthFlow | null = stored ? JSON.parse(stored) : null;
    return flow && validMobileFlow(flow) ? flow : null;
  } catch {
    return null;
  }
}
