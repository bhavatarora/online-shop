"use client";

import { useId, useState } from "react";
import type { Image, ProductForm } from "@/lib/types";
import { samplePrice } from "@/lib/sample-data";
import { formatRupees } from "@/lib/format";
import { ProductPhoto } from "@/features/catalogue/ProductPhoto";
import { mainButton, outlineButton } from "@/features/ui/button";
import { fillVariants, missingForPublish, optionInUse } from "./variants";

const input = "min-h-11 w-full rounded-[8px] border border-line bg-page px-3 focus:border-brand focus:outline-none";
const label = "mb-1 block text-sm font-medium";

function Switch({ checked, onChange, children }: { checked: boolean; onChange: (v: boolean) => void; children: React.ReactNode }) {
  return (
    <label className="flex min-h-11 cursor-pointer items-center gap-3">
      <span className="relative inline-flex">
        <input type="checkbox" role="switch" checked={checked} onChange={(e) => onChange(e.target.checked)} className="peer sr-only" />
        <span className="h-6 w-11 rounded-full bg-line transition-colors peer-checked:bg-brand peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-brand" />
        <span className="absolute top-0.5 left-0.5 size-5 rounded-full bg-white transition-transform peer-checked:translate-x-5" />
      </span>
      {children}
    </label>
  );
}

function OptionEditor({ kind, values, onChange, inUse }: { kind: "size" | "colour"; values: string[]; onChange: (v: string[]) => void; inUse: (v: string) => boolean }) {
  const [typed, setTyped] = useState("");
  const id = useId();
  const add = () => {
    const v = typed.trim();
    if (!v || values.some((x) => x.toLowerCase() === v.toLowerCase()) || values.length >= 20) return;
    onChange([...values, v]);
    setTyped("");
  };
  return (
    <div className="flex flex-col gap-2">
      <ul className="flex flex-wrap gap-2">
        {values.map((v) => (
          <li key={v} className="flex min-h-11 items-center gap-1 rounded-[8px] border border-line pl-3">
            {v}
            <button type="button" disabled={inUse(v)} title={inUse(v) ? "A saved variant uses it; switch the variant off instead" : `Remove ${v}`} aria-label={`Remove ${v}`} onClick={() => onChange(values.filter((x) => x !== v))} className="flex size-11 items-center justify-center text-problem disabled:text-line">
              ×
            </button>
          </li>
        ))}
      </ul>
      <div className="flex gap-2">
        <label htmlFor={id} className="sr-only">
          New {kind}
        </label>
        <input id={id} value={typed} maxLength={40} onChange={(e) => setTyped(e.target.value)} onKeyDown={(e) => { if (e.key === "Enter") { e.preventDefault(); add(); } }} placeholder={kind === "size" ? "For example M or 500 ml" : "For example Navy"} className={`${input} max-w-60`} />
        <button type="button" className={outlineButton} onClick={add}>
          Add {kind}
        </button>
      </div>
    </div>
  );
}

/**
 * Product form: text, keywords, MRP and discount with live price, featured position,
 * sizes and colours, the variant table, packaging details, photos, Save, Publish, Archive.
 */
export function ProductFormView({ initial, images }: { initial: ProductForm; images: (Image & { colourId?: string })[] }) {
  const [form, setForm] = useState(initial);
  const [hasSizes, setHasSizes] = useState(initial.sizes.length > 0);
  const [hasColours, setHasColours] = useState(initial.colours.length > 0);
  const [mrpText, setMrpText] = useState(initial.mrpPaise ? String(initial.mrpPaise / 100) : "");
  const [message, setMessage] = useState<{ text: string; good: boolean } | null>(null);
  const isNew = !initial.id;

  const sizes = hasSizes ? form.sizes.map((s) => s.value) : [];
  const colours = hasColours ? form.colours.map((c) => c.value) : [];
  const variants = fillVariants(sizes, colours, form.variants);
  const mrpPaise = Math.round(Number(mrpText) * 100) || 0;
  const pricePaise = mrpPaise >= 100 ? samplePrice(mrpPaise, form.discountPercent) : 0;

  const set = <K extends keyof ProductForm>(key: K, value: ProductForm[K]) => setForm({ ...form, [key]: value });
  const setOptions = (kind: "sizes" | "colours", values: string[]) =>
    setForm({ ...form, [kind]: values.map((v) => form[kind].find((o) => o.value === v) ?? { value: v }) });
  const setVariant = (i: number, patch: Partial<ProductForm["variants"][number]>) => {
    const next = variants.map((v, j) => (j === i ? { ...v, ...patch } : v));
    setForm({ ...form, variants: next });
  };

  const publish = () => {
    const missing = missingForPublish(variants, isNew ? 0 : images.length);
    if (missing.length) {
      setMessage({ good: false, text: `Cannot publish yet: ${missing.map((m) => (m === "IMAGE" ? "add at least one photo" : "switch on at least one variant")).join(" and ")}.` });
    } else {
      setForm({ ...form, status: "PUBLISHED" });
      setMessage({ good: true, text: "Published. (Prototype: nothing is saved.)" });
    }
  };

  return (
    <form className="flex max-w-4xl flex-col gap-8 pb-8" onSubmit={(e) => { e.preventDefault(); setMessage({ good: true, text: "Saved. (Prototype: nothing is saved.)" }); }}>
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
          <input id="name" className={input} maxLength={150} required value={form.name} onChange={(e) => set("name", e.target.value)} />
          {form.slug && <p className="mt-1 text-sm text-muted">Page address: /products/{form.slug}</p>}
        </div>
        <div>
          <label htmlFor="description" className={label}>Description</label>
          <textarea id="description" rows={4} className={`${input} py-2`} value={form.description} onChange={(e) => set("description", e.target.value)} />
        </div>
        <div>
          <label htmlFor="keywords" className={label}>Keywords</label>
          <input id="keywords" className={input} maxLength={300} aria-describedby="keywords-hint" value={form.keywords} onChange={(e) => set("keywords", e.target.value)} />
          <p id="keywords-hint" className="mt-1 text-sm text-muted">Words customers may search, such as clothes, clothing, men</p>
        </div>
      </section>

      <section className="grid gap-4 sm:grid-cols-3">
        <div>
          <label htmlFor="mrp" className={label}>MRP (₹)</label>
          <input id="mrp" className={input} inputMode="decimal" value={mrpText} onChange={(e) => setMrpText(e.target.value.replace(/[^\d.]/g, ""))} />
        </div>
        <div>
          <label htmlFor="discount" className={label}>Discount (%)</label>
          <input id="discount" type="number" min={0} max={90} className={input} value={form.discountPercent} onChange={(e) => set("discountPercent", Math.min(90, Math.max(0, Number(e.target.value) || 0)))} />
        </div>
        <div>
          <p className={label}>Customer pays</p>
          <p className="flex min-h-11 items-center text-xl font-semibold" aria-live="polite">
            {pricePaise ? formatRupees(pricePaise) : "—"}
          </p>
        </div>
        <div>
          <label htmlFor="featured" className={label}>Featured position <span className="font-normal text-muted">(optional)</span></label>
          <input id="featured" type="number" min={1} className={input} value={form.featuredRank ?? ""} onChange={(e) => set("featuredRank", e.target.value ? Number(e.target.value) : undefined)} />
        </div>
      </section>

      <section className="flex flex-col gap-4">
        <h2 className="text-xl font-semibold">Sizes and colours</h2>
        <Switch checked={hasSizes} onChange={setHasSizes}>Comes in sizes</Switch>
        {hasSizes && <OptionEditor kind="size" values={form.sizes.map((s) => s.value)} onChange={(v) => setOptions("sizes", v)} inUse={(v) => optionInUse("size", v, form.variants)} />}
        <Switch checked={hasColours} onChange={setHasColours}>Comes in colours</Switch>
        {hasColours && <OptionEditor kind="colour" values={form.colours.map((c) => c.value)} onChange={(v) => setOptions("colours", v)} inUse={(v) => optionInUse("colour", v, form.variants)} />}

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
                <tr key={`${v.size}-${v.colour}-${i}`} className="border-b border-line">
                  {hasSizes && <td className="py-1 pr-3">{v.size}</td>}
                  {hasColours && <td className="py-1 pr-3">{v.colour}</td>}
                  <td className="py-1 pr-3">
                    <input aria-label={`SKU for ${[v.size, v.colour].filter(Boolean).join(" ") || "the product"}`} className={`${input} max-w-48`} maxLength={40} value={v.sku ?? ""} onChange={(e) => setVariant(i, { sku: e.target.value })} />
                  </td>
                  <td className="py-1">
                    <input type="checkbox" aria-label="On sale" checked={v.active} onChange={(e) => setVariant(i, { active: e.target.checked })} className="size-5 accent-[var(--brand)]" />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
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

      <section className="flex flex-col gap-3">
        <h2 className="text-xl font-semibold">Photos</h2>
        {isNew ? (
          <p className="rounded-[8px] bg-grey p-4 text-muted">Save the product first, then add photos.</p>
        ) : (
          <>
            <ul className="grid grid-cols-2 gap-4 sm:grid-cols-4">
              {images.map((img, i) => (
                <li key={i} className="flex flex-col gap-1 text-sm">
                  <ProductPhoto image={img} sizes="200px" />
                  <span className="text-muted">{img.colourId ? form.colours.find((c) => c.id === img.colourId)?.value : "All colours"}</span>
                </li>
              ))}
            </ul>
            <p className="text-sm text-muted">Adding, ordering and deleting photos comes in session 7.</p>
          </>
        )}
      </section>

      <div className="sticky bottom-0 flex flex-wrap items-center gap-3 border-t border-line bg-page py-3">
        <button type="submit" className={mainButton}>Save</button>
        {!isNew && form.status !== "PUBLISHED" && (
          <button type="button" className={outlineButton} onClick={publish}>Publish</button>
        )}
        {!isNew && form.status === "PUBLISHED" && (
          <button type="button" className={outlineButton} onClick={() => { setForm({ ...form, status: "ARCHIVED" }); setMessage({ good: true, text: "Archived: customers no longer see it. (Prototype: nothing is saved.)" }); }}>
            Archive
          </button>
        )}
        <p role="status" className={`text-sm empty:hidden ${message?.good ? "text-good" : "text-problem"}`}>
          {message?.text}
        </p>
      </div>
    </form>
  );
}
