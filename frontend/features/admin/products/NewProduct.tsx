"use client";

import { useEffect, useRef, useState } from "react";
import { EMPTY_PRODUCT, ProductFormView } from "@/features/admin/ProductFormView";

/**
 * Next.js keeps a page that was left, with everything typed in it. After creating a product the next visit must start
 * with an empty form, so the form is replaced when the page is hidden.
 */
export function NewProduct() {
  const [formNumber, setFormNumber] = useState(0);
  const created = useRef(false);

  useEffect(() => () => {
    if (created.current) {
      created.current = false;
      setFormNumber((n) => n + 1);
    }
  }, []);

  return <ProductFormView key={formNumber} initial={EMPTY_PRODUCT} onCreated={() => { created.current = true; }} />;
}
