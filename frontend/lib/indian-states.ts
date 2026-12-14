import type { Schemas } from "@/lib/api/client";

export type StateCode = Schemas["Address"]["state"];

/** The 28 states and 8 union territories: the code stored by the backend and the name shown. */
export const INDIAN_STATES: { code: StateCode; name: string }[] = [
  { code: "ANDHRA_PRADESH", name: "Andhra Pradesh" },
  { code: "ARUNACHAL_PRADESH", name: "Arunachal Pradesh" },
  { code: "ASSAM", name: "Assam" },
  { code: "BIHAR", name: "Bihar" },
  { code: "CHHATTISGARH", name: "Chhattisgarh" },
  { code: "GOA", name: "Goa" },
  { code: "GUJARAT", name: "Gujarat" },
  { code: "HARYANA", name: "Haryana" },
  { code: "HIMACHAL_PRADESH", name: "Himachal Pradesh" },
  { code: "JHARKHAND", name: "Jharkhand" },
  { code: "KARNATAKA", name: "Karnataka" },
  { code: "KERALA", name: "Kerala" },
  { code: "MADHYA_PRADESH", name: "Madhya Pradesh" },
  { code: "MAHARASHTRA", name: "Maharashtra" },
  { code: "MANIPUR", name: "Manipur" },
  { code: "MEGHALAYA", name: "Meghalaya" },
  { code: "MIZORAM", name: "Mizoram" },
  { code: "NAGALAND", name: "Nagaland" },
  { code: "ODISHA", name: "Odisha" },
  { code: "PUNJAB", name: "Punjab" },
  { code: "RAJASTHAN", name: "Rajasthan" },
  { code: "SIKKIM", name: "Sikkim" },
  { code: "TAMIL_NADU", name: "Tamil Nadu" },
  { code: "TELANGANA", name: "Telangana" },
  { code: "TRIPURA", name: "Tripura" },
  { code: "UTTAR_PRADESH", name: "Uttar Pradesh" },
  { code: "UTTARAKHAND", name: "Uttarakhand" },
  { code: "WEST_BENGAL", name: "West Bengal" },
  { code: "ANDAMAN_AND_NICOBAR_ISLANDS", name: "Andaman and Nicobar Islands" },
  { code: "CHANDIGARH", name: "Chandigarh" },
  { code: "DADRA_AND_NAGAR_HAVELI_AND_DAMAN_AND_DIU", name: "Dadra and Nagar Haveli and Daman and Diu" },
  { code: "DELHI", name: "Delhi" },
  { code: "JAMMU_AND_KASHMIR", name: "Jammu and Kashmir" },
  { code: "LADAKH", name: "Ladakh" },
  { code: "LAKSHADWEEP", name: "Lakshadweep" },
  { code: "PUDUCHERRY", name: "Puducherry" },
];

/** "KARNATAKA" → "Karnataka"; names that are already names stay as they are. */
export function stateName(code: string): string {
  return INDIAN_STATES.find((s) => s.code === code)?.name ?? code;
}
