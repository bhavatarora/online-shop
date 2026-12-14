"use client";

import { useRef, useState } from "react";
import { ApiFailure } from "@/features/account/useAccount";
import { ProductPhoto } from "@/features/catalogue/ProductPhoto";
import { dangerButton, outlineButton } from "@/features/ui/button";
import { MAX_PHOTOS, moved, PHOTO_TYPES, photoProblem } from "./photos";
import type { Photo, usePhotos } from "./usePhotos";
import { Spinner } from "@/features/ui/Spinner";

type Colour = { id?: string | null; value: string };

const field = "min-h-11 w-full rounded-[8px] border border-line bg-page px-2 text-sm focus:border-brand focus:outline-none";
const arrow = "flex size-11 items-center justify-center rounded-[8px] border border-line hover:border-brand hover:text-brand disabled:text-line disabled:hover:border-line";

function Description({ photo, onSave }: { photo: Photo; onSave: (alt: string) => void }) {
  const [text, setText] = useState(photo.alt);
  const save = () => {
    const alt = text.trim();
    if (!alt) setText(photo.alt);
    else if (alt !== photo.alt) onSave(alt);
  };
  return (
    <label className="text-sm text-muted">
      Description
      <input className={`${field} text-ink`} value={text} maxLength={150} onChange={(e) => setText(e.target.value)} onBlur={save}
        onKeyDown={(e) => { if (e.key === "Enter") { e.preventDefault(); save(); } }} />
    </label>
  );
}

export function PhotosEditor({ editor, colours }: { editor: ReturnType<typeof usePhotos>; colours: Colour[] }) {
  const { photos, busy } = editor;
  const fileInput = useRef<HTMLInputElement>(null);
  const [problems, setProblems] = useState<string[]>([]);
  const [uploading, setUploading] = useState<{ done: number; total: number } | null>(null);
  const [deleting, setDeleting] = useState<string | null>(null);
  const [changing, setChanging] = useState<string | null>(null);
  const savedColours = colours.filter((c) => c.id);
  const full = photos.length >= MAX_PHOTOS;

  const upload = async (files: File[]) => {
    const found: string[] = [];
    for (const [i, file] of files.entries()) {
      setUploading({ done: i, total: files.length });
      const problem = photoProblem(file);
      if (problem) {
        found.push(problem);
        continue;
      }
      try {
        await editor.add(file);
      } catch (e) {
        const code = e instanceof ApiFailure ? e.error?.code : undefined;
        if (code === "VALIDATION_FAILED") {
          found.push(`“${file.name}” was not added: a product has at most ${MAX_PHOTOS} photos.`);
          break;
        }
        found.push(code === "IMAGE_NOT_ACCEPTED"
          ? `“${file.name}” was not accepted. Use a JPEG or PNG photo of at most 10 MB and 40 megapixels.`
          : `“${file.name}” could not be uploaded. Please try again.`);
      }
    }
    setUploading(null);
    setProblems(found);
  };

  const change = async (id: string, action: Promise<void>) => {
    setProblems([]);
    setChanging(id);
    try {
      await action;
    } catch (e) {
      const code = e instanceof ApiFailure ? e.error?.code : undefined;
      if (code === "VERSION_CONFLICT" || code === "NOT_FOUND") {
        setProblems(["Someone else changed the photos in the meantime. These are the latest; please try again."]);
        await editor.reload().catch(() => undefined);
      } else if (code === "LAST_IMAGE") {
        setProblems(["A published product needs at least one photo. Add another one first, or archive the product."]);
      } else {
        setProblems(["Could not save the photos. Please try again."]);
      }
    } finally {
      setChanging((current) => (current === id ? null : current));
    }
  };

  const edit = (id: string, patch: Partial<Photo>) =>
    change(id, editor.arrange((all) => all.map((p) => (p.id === id ? { ...p, ...patch } : p))));
  const move = (id: string, by: number) =>
    change(id, editor.arrange((all) => {
      const from = all.findIndex((p) => p.id === id);
      return moved(all, from, from + by);
    }));

  return (
    <div className="flex flex-col gap-4">
      <p className="text-sm text-muted">
        JPEG or PNG, at most 10 MB each, up to {MAX_PHOTOS} photos. The first photo is shown in the product list. Photo changes are saved at once.
      </p>
      <div className="flex flex-wrap items-center gap-3">
        <input ref={fileInput} type="file" multiple accept={PHOTO_TYPES.join(",")} className="hidden" aria-label="Choose photos"
          onChange={(e) => {
            const files = [...(e.target.files ?? [])];
            e.target.value = ""; // so the same file can be chosen again
            if (files.length) upload(files);
          }} />
        <button type="button" className={outlineButton} disabled={full || uploading !== null} onClick={() => fileInput.current?.click()}>
          Add photos
        </button>
        <span role="status" className="flex items-center gap-2 text-sm text-muted">
          {(uploading || busy) && <Spinner className="size-5 text-brand" />}
          {uploading ? `Uploading ${uploading.done + 1} of ${uploading.total}…` : busy ? "Saving…" : full ? "The maximum number of photos is reached." : ""}
        </span>
      </div>
      {problems.length > 0 && (
        <ul role="alert" className="text-sm text-problem">
          {problems.map((p) => <li key={p}>{p}</li>)}
        </ul>
      )}

      {photos.length > 0 && (
        <ul className="grid grid-cols-1 gap-4 min-[420px]:grid-cols-2 md:grid-cols-3">
          {photos.map((p, i) => (
            <li key={p.id} className="flex flex-col gap-2 rounded-[8px] border border-line p-3">
              <div className="relative">
                <ProductPhoto image={p} sizes="(min-width: 768px) 280px, 50vw" />
                {i === 0 && (
                  <span className="absolute top-2 left-2 rounded-full bg-brand px-2 text-sm font-medium text-white">First photo</span>
                )}
                {changing === p.id && (
                  <span className="absolute inset-0 flex items-center justify-center rounded-[8px] bg-white/60 text-brand">
                    <Spinner className="size-8" />
                  </span>
                )}
              </div>
              {savedColours.length > 0 && (
                <label className="text-sm text-muted">
                  Colour
                  <select className={`${field} text-ink`} value={p.colourId ?? ""} onChange={(e) => edit(p.id, { colourId: e.target.value || null })}>
                    <option value="">All colours</option>
                    {savedColours.map((c) => <option key={c.id} value={c.id!}>{c.value}</option>)}
                  </select>
                </label>
              )}
              <Description photo={p} onSave={(alt) => edit(p.id, { alt })} />
              {deleting === p.id ? (
                <div role="alertdialog" aria-label="Delete this photo?" className="flex flex-wrap items-center gap-2">
                  <span className="w-full text-sm">Delete this photo?</span>
                  <button type="button" className={`${dangerButton} border border-problem`}
                    onClick={() => { setDeleting(null); change(p.id, editor.remove(p.id)); }}>
                    Yes, delete
                  </button>
                  <button type="button" className={outlineButton} onClick={() => setDeleting(null)}>Keep it</button>
                </div>
              ) : (
                <div className="flex items-center gap-2">
                  <button type="button" className={arrow} aria-label={`Move photo ${i + 1} earlier`} title="Move earlier" disabled={i === 0} onClick={() => move(p.id, -1)}>←</button>
                  <button type="button" className={arrow} aria-label={`Move photo ${i + 1} later`} title="Move later" disabled={i === photos.length - 1} onClick={() => move(p.id, 1)}>→</button>
                  <button type="button" className={`${dangerButton} ml-auto`} aria-label={`Delete photo ${i + 1}`} onClick={() => setDeleting(p.id)}>Delete</button>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
