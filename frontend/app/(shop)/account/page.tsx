import type { Metadata } from "next";
import { AccountView } from "@/features/account/AccountView";

export const metadata: Metadata = { title: "My account", robots: { index: false } };

export default function AccountPage() {
  return (
    <>
      <h1 className="mb-6 text-[28px] font-semibold">My account</h1>
      <AccountView />
    </>
  );
}
