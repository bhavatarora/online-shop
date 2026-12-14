import { formatRupees } from "@/lib/format";

/** Price in bold, MRP crossed out, then "15% off". */
export function Price({
  pricePaise,
  mrpPaise,
  discountPercent,
  size = "base",
}: {
  pricePaise: number;
  mrpPaise: number;
  discountPercent: number;
  size?: "base" | "large";
}) {
  return (
    <p className={`flex flex-wrap items-baseline gap-x-2 ${size === "large" ? "text-2xl" : "text-base"}`}>
      <span className="font-semibold">{formatRupees(pricePaise)}</span>
      {discountPercent > 0 && (
        <>
          <span className={`text-muted line-through ${size === "large" ? "text-base" : "text-sm"}`}>
            <span className="sr-only">MRP </span>
            {formatRupees(mrpPaise)}
          </span>
          <span className={`font-medium text-problem ${size === "large" ? "text-base" : "text-sm"}`}>
            {discountPercent}% off
          </span>
        </>
      )}
    </p>
  );
}
