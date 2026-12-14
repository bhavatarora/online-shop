/*
 * Address rules from LLD section 6, checked in the form so the customer sees
 * mistakes at once. The backend checks them again.
 */

/** Indian mobile number, stored as +91 and 10 digits. Returns undefined if not valid. */
export function normalisePhone(text: string): string | undefined {
  const digits = text.replace(/[\s-]/g, "").replace(/^(\+91|0091|91(?=\d{10}$)|0(?=\d{10}$))/, "");
  return /^[6-9]\d{9}$/.test(digits) ? `+91${digits}` : undefined;
}

/** PIN code: 6 digits, not starting with 0. */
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
