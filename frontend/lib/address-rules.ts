/*
 * Address rules, checked in the form so the customer sees
 * mistakes at once. The backend checks them again.
 */

export function normalisePhone(text: string): string | undefined {
  const digits = text.replace(/[\s-]/g, "").replace(/^(\+91|0091|91(?=\d{10}$)|0(?=\d{10}$))/, "");
  return /^[6-9]\d{9}$/.test(digits) ? `+91${digits}` : undefined;
}

export const isPinCode = (text: string) => /^[1-9]\d{5}$/.test(text.trim());

export type AddressInput = {
  recipientName: string;
  phone: string;
  line1: string;
  line2: string;
  landmark: string;
  city: string;
  state: string;
  pinCode: string;
};

export function addressErrors(a: AddressInput): Partial<Record<keyof AddressInput, string>> {
  const e: Partial<Record<keyof AddressInput, string>> = {};
  if (!a.recipientName.trim()) e.recipientName = "Enter the name of the person receiving the parcel.";
  if (!normalisePhone(a.phone)) e.phone = "Enter a 10-digit Indian mobile number.";
  if (!a.line1.trim()) e.line1 = "Enter the house number and street.";
  if (!a.city.trim()) e.city = "Enter the city or town.";
  if (!a.state) e.state = "Choose the state.";
  if (!isPinCode(a.pinCode)) e.pinCode = "Enter a 6-digit PIN code that does not start with 0.";
  return e;
}

/** What a number field keeps of the typed text: digits only, at most `max` of them. */
export const digitsOnly = (text: string, max: number) => text.replace(/\D/g, "").slice(0, max);

/**
 * What a mobile number field keeps: its 10 digits. A pasted +91 or 0091 in front is dropped, and so is 91 in front of a
 * pasted 12-digit number; typing never goes beyond 10 digits.
 */
export function mobileDigits(text: string): string {
  const t = text.trim().replace(/[\s-]/g, "");
  let d = t.startsWith("+91") ? t.slice(3) : t.startsWith("0091") ? t.slice(4) : t;
  d = d.replace(/\D/g, "");
  if (d.length === 12 && d.startsWith("91")) d = d.slice(2);
  return d.slice(0, 10);
}

/** For fields that take the 10 digits only, without +91. */
export function mobileError(digits: string): string | undefined {
  if (digits.trim() === "") return "Enter the 10-digit mobile number.";
  if (!/^\d{10}$/.test(digits)) return "The mobile number has 10 digits.";
  if (!/^[6-9]/.test(digits)) return "An Indian mobile number starts with 6, 7, 8 or 9.";
  return undefined;
}

/** A plain check that catches typing mistakes in an email address. */
export const isEmail = (text: string) => /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(text.trim());
