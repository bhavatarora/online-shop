import type { Image } from "@/lib/types";

/**
 * Product photo, 4:5 on grey. Real photos (session 7) are served as
 * {baseUrl}/400.jpg, /800.jpg and /1600.jpg. The prototype's sample photos
 * (baseUrl "/sample/...") are single drawings in public/sample.
 */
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
  const sample = image.baseUrl.startsWith("/sample/");
  return (
    // eslint-disable-next-line @next/next/no-img-element
    <img
      src={sample ? `${image.baseUrl}.svg` : `${image.baseUrl}/800.jpg`}
      srcSet={
        sample ? undefined : `${image.baseUrl}/400.jpg 400w, ${image.baseUrl}/800.jpg 800w, ${image.baseUrl}/1600.jpg 1600w`
      }
      sizes={sample ? undefined : sizes}
      alt={image.alt}
      width={image.width}
      height={image.height}
      loading="lazy"
      decoding="async"
      className="aspect-[4/5] w-full rounded-[8px] bg-grey object-cover"
    />
  );
}
