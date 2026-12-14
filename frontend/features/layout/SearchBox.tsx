import { SearchIcon } from "@/features/ui/icons";

/** Searches only on Enter or the search button; a new search starts at page 1. */
export function SearchBox({ defaultValue = "", className = "" }: { defaultValue?: string; className?: string }) {
  return (
    <form action="/products" role="search" className={`flex ${className}`}>
      <label htmlFor="site-search" className="sr-only">
        Search products
      </label>
      <input
        id="site-search"
        name="q"
        type="search"
        maxLength={100}
        defaultValue={defaultValue}
        placeholder="Search shirts, bottles, gifts…"
        className="min-h-11 w-full min-w-0 rounded-l-[8px] border border-r-0 border-line bg-page px-3 text-base placeholder:text-muted focus:border-brand focus:outline-none"
      />
      <button
        type="submit"
        aria-label="Search"
        className="flex min-h-11 min-w-11 items-center justify-center rounded-r-[8px] border border-brand bg-brand text-white hover:bg-brand-hover"
      >
        <SearchIcon className="size-5" />
      </button>
    </form>
  );
}
