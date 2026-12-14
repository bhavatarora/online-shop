import Link from "next/link";
import { LinkSpinner } from "./LinkSpinner";

export function Pagination({
  page,
  totalPages,
  hrefFor,
}: {
  page: number;
  totalPages: number;
  hrefFor: (page: number) => string;
}) {
  if (totalPages <= 1) return null;
  const pages = Array.from({ length: totalPages }, (_, i) => i + 1).filter(
    (n) => n === 1 || n === totalPages || Math.abs(n - page) <= 1,
  );
  const cell = "relative flex min-h-11 min-w-11 items-center justify-center rounded-[8px] px-3";
  return (
    <nav aria-label="Pages" className="mt-8 flex flex-wrap items-center justify-center gap-1">
      {page > 1 && (
        <Link href={hrefFor(page - 1)} className={`${cell} text-brand hover:bg-grey`}>
          Previous
          <LinkSpinner />
        </Link>
      )}
      {pages.map((n, i) => (
        <span key={n} className="flex items-center gap-1">
          {i > 0 && pages[i - 1] !== n - 1 && <span className="px-1 text-muted">…</span>}
          {n === page ? (
            <span aria-current="page" className={`${cell} bg-brand font-semibold text-white`}>
              {n}
            </span>
          ) : (
            <Link href={hrefFor(n)} className={`${cell} hover:bg-grey`}>
              {n}
              <LinkSpinner />
            </Link>
          )}
        </span>
      ))}
      {page < totalPages && (
        <Link href={hrefFor(page + 1)} className={`${cell} text-brand hover:bg-grey`}>
          Next
          <LinkSpinner />
        </Link>
      )}
    </nav>
  );
}
