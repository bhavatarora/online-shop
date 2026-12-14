/** A variant row of the product form (the API's ProductForm variant). */
type FormVariant = { id?: string | null; size?: string | null; colour?: string | null; sku?: string | null; active: boolean };

const same = (a?: string | null, b?: string | null) => (a ?? "").toLowerCase() === (b ?? "").toLowerCase();

/**
 * The variant table holds every combination of the sizes and colours. Existing rows
 * keep their ID, SKU and active switch; new combinations start active. With neither
 * sizes nor colours there is one default variant.
 */
export function fillVariants(sizes: string[], colours: string[], current: FormVariant[]): FormVariant[] {
  const sizeList: (string | undefined)[] = sizes.length ? sizes : [undefined];
  const colourList: (string | undefined)[] = colours.length ? colours : [undefined];
  const rows: FormVariant[] = [];
  for (const size of sizeList) {
    for (const colour of colourList) {
      const existing = current.find((v) => same(v.size, size) && same(v.colour, colour));
      rows.push(existing ?? { size, colour, active: true });
    }
  }
  // A saved variant is never dropped; it can only be switched off.
  for (const v of current) {
    if (v.id && !rows.includes(v)) rows.push({ ...v, active: false });
  }
  return rows;
}

/** An option can be removed only if no saved variant uses it. */
export function optionInUse(kind: "size" | "colour", value: string, variants: FormVariant[]) {
  return variants.some((v) => v.id && same(kind === "size" ? v.size : v.colour, value));
}

/** Publishing needs at least one active variant and one image. */
export function missingForPublish(variants: FormVariant[], imageCount: number): ("VARIANT" | "IMAGE")[] {
  const missing: ("VARIANT" | "IMAGE")[] = [];
  if (!variants.some((v) => v.active)) missing.push("VARIANT");
  if (imageCount === 0) missing.push("IMAGE");
  return missing;
}
