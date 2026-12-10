export interface ConsentState {
  agreeTerms: boolean
  agreePrivacy: boolean
  ageOver14: boolean
  agreeMarketing: boolean
}

export const EMPTY_CONSENT: ConsentState = { agreeTerms: false, agreePrivacy: false, ageOver14: false, agreeMarketing: false }

export function requiredConsentGiven(c: ConsentState) {
  return c.agreeTerms && c.agreePrivacy && c.ageOver14
}
