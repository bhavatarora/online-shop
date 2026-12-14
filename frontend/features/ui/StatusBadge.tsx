import type { OrderStatus } from "@/lib/types";

/** Status colours always come with words, never colour alone. */
const LABELS: Record<OrderStatus, { text: string; tone: "good" | "waiting" | "problem" | "plain" }> = {
  AWAITING_PAYMENT: { text: "Waiting for payment", tone: "waiting" },
  AWAITING_CONFIRMATION: { text: "Waiting for confirmation", tone: "waiting" },
  CONFIRMED: { text: "Confirmed", tone: "good" },
  PACKED: { text: "Packed", tone: "good" },
  SHIPPED: { text: "Shipped", tone: "good" },
  DELIVERED: { text: "Delivered", tone: "good" },
  NOT_DELIVERED: { text: "Not delivered", tone: "problem" },
  CANCELLED: { text: "Cancelled", tone: "plain" },
};

const TONES = {
  good: "bg-[#e6f3ec] text-good",
  waiting: "bg-[#fbf1dd] text-waiting",
  problem: "bg-[#fbe9e7] text-problem",
  plain: "bg-grey text-muted",
};

export const statusText = (s: OrderStatus) => LABELS[s].text;

export function StatusBadge({ status }: { status: OrderStatus }) {
  const { text, tone } = LABELS[status];
  return (
    <span className={`inline-block rounded-full px-3 py-0.5 text-sm font-medium whitespace-nowrap ${TONES[tone]}`}>
      {text}
    </span>
  );
}
