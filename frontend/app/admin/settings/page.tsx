import type { Metadata } from "next";
import { SettingsView } from "@/features/admin/settings/SettingsView";

// The admin frame shows the page only after the login check, so Next.js cannot check it for instant navigation.
export const instant = false;

export const metadata: Metadata = { title: "Settings" };

export default function AdminSettingsPage() {
  return <SettingsView />;
}
