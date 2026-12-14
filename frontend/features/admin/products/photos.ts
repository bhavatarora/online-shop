export const MAX_PHOTOS = 20;
export const PHOTO_TYPES = ["image/jpeg", "image/png"];
const MAX_BYTES = 10 * 1024 * 1024;

/** Checked before sending, so nobody waits for a large upload that will be refused. */
export function photoProblem(file: { name: string; type: string; size: number }): string | null {
  if (!PHOTO_TYPES.includes(file.type)) return `“${file.name}” is not a JPEG or PNG photo.`;
  if (file.size > MAX_BYTES) return `“${file.name}” is larger than 10 MB.`;
  return null;
}

export function moved<T>(list: T[], from: number, to: number): T[] {
  if (to < 0 || to >= list.length) return list;
  const result = [...list];
  result.splice(to, 0, ...result.splice(from, 1));
  return result;
}

export function missingText(missing: ("VARIANT" | "IMAGE")[]): string {
  const parts = missing.map((m) => (m === "IMAGE" ? "a photo" : "a variant on sale"));
  return parts.join(" and ");
}
