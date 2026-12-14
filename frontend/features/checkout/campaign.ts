/* Where a visit came from, such as a link on Instagram: the first one counts and is sent with the order. */

const KEY = "happybag-campaign";

export function campaignFrom(search: string): string | null {
  const params = new URLSearchParams(search);
  const parts = [params.get("utm_source"), params.get("utm_campaign")].map((p) => p?.trim()).filter(Boolean);
  return parts.length ? parts.join(" / ").slice(0, 100) : null;
}

export function keepCampaign() {
  try {
    const campaign = campaignFrom(window.location.search);
    if (campaign && !sessionStorage.getItem(KEY)) sessionStorage.setItem(KEY, campaign);
  } catch {
    // Without storage the order simply has no campaign.
  }
}

export function keptCampaign(): string | null {
  try {
    return sessionStorage.getItem(KEY);
  } catch {
    return null;
  }
}
