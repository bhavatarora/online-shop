import Link from "next/link";

export function Logo({ shopName, href = "/" }: { shopName: string; href?: string }) {
  return (
    <Link href={href} className="flex min-h-11 items-center gap-2 rounded-[8px]">
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img src="/logo.svg" alt="" width={32} height={32} className="size-8" />
      <span className="text-xl font-semibold text-ink">{shopName}</span>
    </Link>
  );
}
