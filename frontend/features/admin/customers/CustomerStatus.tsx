/** Status with words, never colour alone. */
export function CustomerStatus({ status }: { status?: "ACTIVE" | "BLOCKED" | "DELETED" | null }) {
  const [text, tone] =
    status === "ACTIVE"
      ? ["Active", "bg-[#e6f3ec] text-good"]
      : status === "BLOCKED"
        ? ["Blocked", "bg-[#fbe9e7] text-problem"]
        : status === "DELETED"
          ? ["Deleted", "bg-grey text-muted"]
          : ["Never logged in", "bg-grey text-muted"];
  return <span className={`inline-block rounded-full px-3 py-0.5 text-sm font-medium whitespace-nowrap ${tone}`}>{text}</span>;
}

export const sourceText = (source: "WEBSITE" | "ADMIN") => (source === "WEBSITE" ? "Website" : "Added by an admin");
