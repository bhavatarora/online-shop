"use client";

import { useRouter } from "next/navigation";
import { useId, useState } from "react";
import { formatRupees } from "@/lib/format";
import { mainButton, outlineButton } from "@/features/ui/button";
import { ApiFailure } from "@/features/account/useAccount";
import { fillVariants, optionInUse } from "./variants";
import { usePricePreview, useSaveProduct, type ProductForm } from "./products/useProducts";

const input = "min-h-11 w-full rounded-[8px] border border-line bg-page px-3 focus:border-brand focus:outline-none aria-[invalid=true]:border-problem";
const label = "mb-1 block text-sm font-medium";

type Option = ProductForm["sizes"][number];
type Variant = ProductForm["variants"][number];

export const EMPTY_PRODUCT: ProductForm = {
  name: "",
  description: "",
  keywords: "",
  mrpPaise: 0,
  discountPercent: 0,
  sizes: [],
  colours: [],
  variants: [],
};

function Switch({ checked, disabled, onChange, children }: {
  checked: boolean; disabled?: boolean; onChange: (v: boolean) => void; children: React.ReactNode;
}) {
  return (
    <label className={`flex min-h-11 items-center gap-3 ${disabled ? "opacity-60" : "cursor-pointer"}`}>
      <span className="relative inline-flex">
        <input type="checkbox" role="switch" checked={checked} disabled={disabled} onChange={(e) => onChange(e.target.checked)} className="peer sr-only" />
        <span className="h-6 w-11 rounded-full bg-line transition-colors peer-checked:bg-brand peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-brand" />
        <span className="absolute top-0.5 left-0.5 size-5 rounded-full bg-white transition-transform peer-checked:translate-x-5" />
      </span>
      {children}
    </label>
  );
}

function OptionEditor({ kind, options, onChange, inUse, error }: {
  kind: "size" | "colour"; options: Option[]; onChange: (v: Option[]) => void; inUse: (v: string) => boolean; error?: string;
}) {
  const [typed, setTyped] = useState("");
  const id = useId();
  const add = () => {
    const v = typed.trim();
    if (!v || options.some((x) => x.value.toLowerCase() === v.toLowerCase()) || options.length >= 20) return;
    onChange([...options, { value: v }]);
    setTyped("");
  };
  return (
    <div className="flex flex-col gap-2">
      <ul className="flex flex-wrap gap-2">
        {options.map((o) => (
          <li key={o.id ?? o.value} className="flex min-h-11 items-center gap-1 rounded-[8px] border border-line pl-3">
            {o.value}
            <button type="button" disabled={inUse(o.value)}
              title={inUse(o.value) ? "A saved variant uses it; switch the variant off instead" : `Remove ${o.value}`}
              aria-label={`Remove ${o.value}`} onClick={() => onChange(options.filter((x) => x !== o))}
              className="flex size-11 items-center justify-center text-problem disabled:text-line">
              ×
            </button>
          </li>
        ))}
      </ul>
      <div className="flex gap-2">
        <label htmlFor={id} className="sr-only">New {kind}</label>
        <input id={id} value={typed} maxLength={40} onChange={(e) => setTyped(e.target.value)}
          onKeyDown={(e) => { if (e.key === "Enter") { e.preventDefault(); add(); } }}
          placeholder={kind === "size" ? "For example M or 500 ml" : "For example Navy"} className={`${input} max-w-60`} />
        <button type="button" className={outlineButton} onClick={add}>Add {kind}</button>
      </div>
      {error && <p className="text-sm text-problem">{error}</p>}
    </div>
  );
}

/**
 * The product form: text, keywords, MRP and discount with the live price from the backend, featured position, sizes
 * and colours, the variant table with every combination, packaging details. The whole form is saved with its version.
 */
export function ProductFormView({ initial }: { initial: ProductForm }) {
  const router = useRouter();
  const save = useSaveProduct();
  const [form, setForm] = useState(initial);
  const [hasSizes, setHasSizes] = useState(initial.sizes.length > 0);
  const [hasColours, setHasColours] = useState(initial.colours.length > 0);
  const [mrpText, setMrpText] = useState(initial.mrpPaise ? String(initial.mrpPaise / 100) : "");
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [message, setMessage] = useState<{ text: string; good: boolean; reload?: boolean } | null>(null);
  const isNew = !form.id;

  const sizes = hasSizes ? form.sizes : [];
  const colours = hasColours ? form.colours : [];
  const variants: Variant[] = fillVariants(sizes.map((s) => s.value), colours.map((c) => c.value), form.variants);
  const mrpPaise = Math.round(Number(mrpText) * 100) || 0;
  const preview = usePricePreview(mrpPaise, form.discountPercent);
  const savedSizeInUse = form.variants.some((v) => v.id && v.size);
  const savedColourInUse = form.variants.some((v) => v.id && v.colour);

  const set = <K extends keyof ProductForm>(key: K, value: ProductForm[K]) => setForm({ ...form, [key]: value });
  const setVariant = (i: number, patch: Partial<Variant>) =>
    setForm({ ...form, variants: variants.map((v, j) => (j === i ? { ...v, ...patch } : v)) });
  const err = (field: string) => errors[field];
  const variantErrors = Object.entries(errors).filter(([k]) => k.startsWith("variants"));

  const submit = async () => {
    setMessage(null);
    const body: ProductForm = {
      ...form, mrpPaise, sizes, colours, variants,
      keywords: form.keywords ?? "", pricePaise: undefined, images: undefined,
    };
    try {
      const saved = await save.mutateAsync(body);
      setErrors({});
      if (isNew) {
        router.replace(`/admin/products/${saved.id}`);
        return;
      }
      setForm(saved);
      setMessage({ good: true, text: "Saved." });
    } catch (e) {
      const error = e instanceof ApiFailure ? e.error : undefined;
      if (error?.code === "VALIDATION_FAILED" && error.fieldErrors) {
        setErrors(Object.fromEntries(error.fieldErrors.map((f) => [f.field, f.message])));
        setMessage({ good: false, text: "Please correct the marked fields." });
      } else if (error?.code === "VERSION_CONFLICT") {
        setMessage({ good: false, reload: true,
          text: "Someone else saved this product in the meantime. Your changes are still here; reload to see the latest and enter them again." });
      } else if (error?.code === "SKU_ALREADY_USED") {
        setMessage({ good: false, text: "One of the SKUs is already used by another product." });
      } else {
        setMessage({ good: false, text: "Could not save. Please try again." });
      }
    }
  };

  return (
    <form noValidate className="flex max-w-4xl flex-col gap-8 pb-8" onSubmit={(e) => { e.preventDefault(); submit(); }}>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-[28px] font-semibold">{isNew ? "New product" : form.name || "Product"}</h1>
        {form.status && (
          <span className={`rounded-full px-3 py-0.5 text-sm font-medium ${form.status === "PUBLISHED" ? "bg-[#e6f3ec] text-good" : "bg-grey text-muted"}`}>
            {form.status === "PUBLISHED" ? "Published" : form.status === "DRAFT" ? "Draft" : "Archived"}
          </span>
        )}
      </div>

      <section className="grid gap-4">
        <div>
          <label htmlFor="name" className={label}>Name</label>
          <input id="name" className={input} maxLength={150} value={form.name} aria-invalid={!!err("name")} onChange={(e) => set("name", e.target.value)} />
          {err("name") && <p className="mt-1 text-sm text-problem">{err("name")}</p>}
          {form.slug && <p className="mt-1 text-sm text-muted">Page address: /products/{form.slug}</p>}
        </div>
        <div>
          <label htmlFor="description" className={label}>Description</label>
          <textarea id="description" rows={4} className={`${input} py-2`} value={form.description} aria-invalid={!!err("description")} onChange={(e) => set("description", e.target.value)} />
          {err("description") && <p className="mt-1 text-sm text-problem">{err("description")}</p>}
        </div>
        <div>
          <label htmlFor="keywords" className={label}>Keywords <span className="font-normal text-muted">(optional)</span></label>
          <input id="keywords" className={input} maxLength={300} aria-describedby="keywords-hint" value={form.keywords} onChange={(e) => set("keywords", e.target.value)} />
          <p id="keywords-hint" className="mt-1 text-sm text-muted">Words customers may search, such as clothes, clothing, men</p>
        </div>
      </section>

      <section className="grid gap-4 sm:grid-cols-3">
        <div>
          <label htmlFor="mrp" className={label}>MRP (₹)</label>
          <input id="mrp" className={input} inputMode="decimal" value={mrpText} aria-invalid={!!err("mrpPaise")} onChange={(e) => setMrpText(e.target.value.replace(/[^\d.]/g, ""))} />
          {err("mrpPaise") && <p className="mt-1 text-sm text-problem">{err("mrpPaise")}</p>}
        </div>
        <div>
          <label htmlFor="discount" className={label}>Discount (%)</label>
          <input id="discount" type="number" min={0} max={90} className={input} value={form.discountPercent} aria-invalid={!!err("discountPercent")}
            onChange={(e) => set("discountPercent", Math.min(90, Math.max(0, Number(e.target.value) || 0)))} />
          {err("discountPercent") && <p className="mt-1 text-sm text-problem">{err("discountPercent")}</p>}
        </div>
        <div>
          <p className={label}>Customer pays</p>
          <p className="flex min-h-11 items-center text-xl font-semibold" aria-live="polite">
            {preview.data !== undefined && mrpPaise >= 100 ? formatRupees(preview.data) : "—"}
          </p>
        </div>
        <div>
          <label htmlFor="featured" className={label}>Featured position <span className="font-normal text-muted">(optional)</span></label>
          <input id="featured" type="number" min={1} className={input} value={form.featuredRank ?? ""}
            onChange={(e) => set("featuredRank", e.target.value ? Number(e.target.value) : null)} />
          {err("featuredRank") && <p className="mt-1 text-sm text-problem">{err("featuredRank")}</p>}
        </div>
      </section>

      <section className="flex flex-col gap-4">
        <h2 className="text-xl font-semibold">Sizes and colours</h2>
        <Switch checked={hasSizes} disabled={hasSizes && savedSizeInUse} onChange={setHasSizes}>Comes in sizes</Switch>
        {hasSizes && (
          <OptionEditor kind="size" options={form.sizes} onChange={(v) => set("sizes", v)}
            inUse={(v) => optionInUse("size", v, form.variants)} error={err("sizes")} />
        )}
        <Switch checked={hasColours} disabled={hasColours && savedColourInUse} onChange={setHasColours}>Comes in colours</Switch>
        {hasColours && (
          <OptionEditor kind="colour" options={form.colours} onChange={(v) => set("colours", v)}
            inUse={(v) => optionInUse("colour", v, form.variants)} error={err("colours")} />
        )}

        <div className="overflow-x-auto">
          <table className="w-full min-w-[480px] border-collapse text-sm">
            <caption className="mb-2 text-left text-muted">
              {variants.length} {variants.length === 1 ? "variant" : "variants"}; untick the ones you do not sell.
            </caption>
            <thead>
              <tr className="border-b border-line text-left text-muted">
                {hasSizes && <th className="py-2 pr-3 font-medium">Size</th>}
                {hasColours && <th className="py-2 pr-3 font-medium">Colour</th>}
                <th className="py-2 pr-3 font-medium">SKU <span className="font-normal">(optional)</span></th>
                <th className="py-2 font-medium">On sale</th>
              </tr>
            </thead>
            <tbody>
              {variants.map((v, i) => (
                <tr key={v.id ?? `${v.size}-${v.colour}`} className="border-b border-line">
                  {hasSizes && <td className="py-1 pr-3">{v.size ?? "—"}</td>}
                  {hasColours && <td className="py-1 pr-3">{v.colour ?? "—"}</td>}
                  <td className="py-1 pr-3">
                    <input aria-label={`SKU for ${[v.size, v.colour].filter(Boolean).join(" ") || "the product"}`} className={`${input} max-w-48`} maxLength={40}
                      value={v.sku ?? ""} onChange={(e) => setVariant(i, { sku: e.target.value })} />
                  </td>
                  <td className="py-1">
                    <input type="checkbox" aria-label="On sale" checked={v.active} onChange={(e) => setVariant(i, { active: e.target.checked })} className="size-5 accent-[var(--brand)]" />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {variantErrors.length > 0 && (
            <ul className="mt-2 text-sm text-problem">
              {variantErrors.map(([k, m]) => <li key={k}>{m}</li>)}
            </ul>
          )}
        </div>
      </section>

      <section className="grid gap-4 sm:grid-cols-2">
        <h2 className="text-xl font-semibold sm:col-span-2">Packaging details</h2>
        <div>
          <label htmlFor="net" className={label}>Net quantity</label>
          <input id="net" className={input} maxLength={60} value={form.netQuantity ?? ""} onChange={(e) => set("netQuantity", e.target.value)} />
        </div>
        <div>
          <label htmlFor="origin" className={label}>Country of origin</label>
          <input id="origin" className={input} maxLength={60} value={form.countryOfOrigin ?? ""} onChange={(e) => set("countryOfOrigin", e.target.value)} />
        </div>
        <div className="sm:col-span-2">
          <label htmlFor="maker" className={label}>Manufacturer name and address</label>
          <input id="maker" className={input} maxLength={300} value={form.manufacturerDetails ?? ""} onChange={(e) => set("manufacturerDetails", e.target.value)} />
        </div>
      </section>

      <section className="flex flex-col gap-2">
        <h2 className="text-xl font-semibold">Photos and publishing</h2>
        <p className="rounded-[8px] bg-grey p-4 text-muted">Coming soon. New products are saved as drafts.</p>
      </section>

      <div className="sticky bottom-0 flex flex-wrap items-center gap-3 border-t border-line bg-page py-3">
        <button type="submit" className={mainButton} disabled={save.isPending}>
          {save.isPending ? "Saving…" : isNew ? "Create product" : "Save"}
        </button>
        {message?.reload && (
          <button type="button" className={outlineButton} onClick={() => window.location.reload()}>Reload</button>
        )}
        <p role="status" className={`text-sm empty:hidden ${message?.good ? "text-good" : "text-problem"}`}>{message?.text}</p>
      </div>
    </form>
  );
}
