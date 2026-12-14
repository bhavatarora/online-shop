const rupees = new Intl.NumberFormat("en-IN", { maximumFractionDigits: 0 });
const rupeesWithPaise = new Intl.NumberFormat("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });

/** ₹1,299 — paise are shown only when they are not zero (₹1,299.50). */
export function formatRupees(paise: number): string {
  const sign = paise < 0 ? "−" : "";
  const abs = Math.abs(paise);
  const text = abs % 100 === 0 ? rupees.format(abs / 100) : rupeesWithPaise.format(abs / 100);
  return `${sign}₹${text}`;
}

const dateTime = new Intl.DateTimeFormat("en-IN", {
  timeZone: "Asia/Kolkata",
  day: "numeric",
  month: "short",
  year: "numeric",
  hour: "numeric",
  minute: "2-digit",
});
const dateOnly = new Intl.DateTimeFormat("en-IN", {
  timeZone: "Asia/Kolkata",
  day: "numeric",
  month: "short",
  year: "numeric",
});

/** Times are stored in UTC and shown in India time. */
export const formatDateTime = (iso: string) => dateTime.format(new Date(iso));

/** A date without time, such as "2026-12-10". */
export const formatDate = (isoDate: string) =>
  dateOnly.format(new Date(isoDate.length === 10 ? `${isoDate}T12:00:00+05:30` : isoDate));

/** "+919876543210" → "+91 98765 43210"; anything else unchanged. */
export function formatPhone(phone: string): string {
  const m = /^\+91(\d{5})(\d{5})$/.exec(phone);
  return m ? `+91 ${m[1]} ${m[2]}` : phone;
}
