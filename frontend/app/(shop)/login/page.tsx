import type { Metadata } from "next";
import { Suspense } from "react";
import { GoogleLink } from "@/features/identity/GoogleLink";
import { LOGIN_ERRORS, safeReturnTo } from "@/features/identity/login-messages";
import { googleUrl } from "@/lib/api/client";
import { Loading } from "@/features/ui/Spinner";

export const metadata: Metadata = { title: "Log in", robots: { index: false } };

type Query = { returnTo?: string; error?: string };

async function LoginBox({ searchParams }: { searchParams: Promise<Query> }) {
  const { returnTo, error } = await searchParams;
  const message = error ? (LOGIN_ERRORS[error] ?? LOGIN_ERRORS.failed) : null;
  return (
    <div className="mx-auto flex max-w-sm flex-col gap-6 py-8 text-center">
      <div>
        <h1 className="text-[28px] font-semibold">Log in</h1>
        <p className="mt-1 text-muted">Use your Google account. There is no separate password for the shop.</p>
      </div>
      {message && (
        <p role="alert" className="rounded-[8px] bg-[#fbe9e7] px-4 py-3 text-left text-problem">
          {message}
        </p>
      )}
      <GoogleLink href={googleUrl(safeReturnTo(returnTo))} />
      <p className="text-sm text-muted">We use your name and email address only to run your account and orders.</p>
    </div>
  );
}

export default function LoginPage({ searchParams }: PageProps<"/login">) {
  return (
    <Suspense fallback={<Loading>Loading…</Loading>}>
      <LoginBox searchParams={searchParams as Promise<Query>} />
    </Suspense>
  );
}
