import type { Image } from "@/lib/types";

export function ProductPhoto({
  image,
  sizes = "(min-width: 1024px) 25vw, 50vw",
  small = false,
}: {
  image: Image | null;
  sizes?: string;
  /** Thumbnails: no "No photo" text. */
  small?: boolean;
}) {
  if (!image) {
    return (
      <div className="flex aspect-[4/5] w-full items-center justify-center rounded-[8px] bg-grey text-sm text-muted">
        {small ? "" : "No photo"}
      </div>
    );
  }
  return (
    // eslint-disable-next-line @next/next/no-img-element
    <img
      src={`${image.baseUrl}/800.jpg`}
      srcSet={`${image.baseUrl}/400.jpg 400w, ${image.baseUrl}/800.jpg 800w, ${image.baseUrl}/1600.jpg 1600w`}
      sizes={sizes}
      alt={image.alt}
      width={image.width}
      height={image.height}
      loading="lazy"
      decoding="async"
      className="aspect-[4/5] w-full rounded-[8px] bg-grey object-cover"
    />
  );
}
