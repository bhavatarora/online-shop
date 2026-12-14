"use client";

import { useEffect } from "react";
import { keepCampaign } from "./campaign";

export function KeepCampaign() {
  useEffect(keepCampaign, []);
  return null;
}
