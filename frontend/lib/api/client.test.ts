import { describe, expect, it, vi } from "vitest";
import { browserApi, serverApi, type ApiError, type Schemas } from "./client";

const shopInfo: Schemas["ShopInfo"] = {
  name: "HappyBag",
  publicUrl: "http://localhost:3000",
  email: "shop@example.com",
  phone: "+91 00000 00000",
  address: "Address",
  delivery: { chargePaise: 2000, freeFromPaise: 50000 },
  returnPolicy: { accepted: true, days: 7, reasons: ["DEFECTIVE", "DAMAGED", "WRONG_ITEM"], text: "Policy" },
  paymentMethods: ["ONLINE", "COD"],
};

const json = (status: number, body: unknown, type = "application/json") =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": type } });

describe("generated API client", () => {
  it("calls the shop info endpoint on the same address in the browser", async () => {
    const fetchFn = vi.fn<(req: Request) => Promise<Response>>(async () => json(200, shopInfo));
    const { data } = await browserApi(fetchFn as unknown as typeof fetch, "http://localhost:3000").GET("/api/v1/shop-info");
    expect(data?.delivery.chargePaise).toBe(2000);
    expect(data?.paymentMethods).toEqual(["ONLINE", "COD"]);
    expect(new URL(fetchFn.mock.calls[0][0].url).pathname).toBe("/api/v1/shop-info");
  });

  it("calls the backend directly and uncached from Server Components", async () => {
    const fetchFn = vi.fn<(req: Request) => Promise<Response>>(async () => json(200, shopInfo));
    await serverApi(fetchFn as unknown as typeof fetch).GET("/api/v1/shop-info");
    const request = fetchFn.mock.calls[0][0];
    expect(request.url).toBe("http://localhost:8090/api/v1/shop-info");
    expect(request.cache).toBe("no-store");
  });

  it("forwards the shop address for Server Component calls", async () => {
    const fetchFn = vi.fn<(req: Request) => Promise<Response>>(async () => json(200, shopInfo));
    await serverApi(fetchFn as unknown as typeof fetch, "second.test").GET("/api/v1/shop-info");
    const request = fetchFn.mock.calls[0][0];
    expect(request.headers.get("X-Shop-Host")).toBe("second.test");
    expect(request.cache).toBe("no-store");
  });

  it("returns the API error with its code", async () => {
    const problem: ApiError = { status: 503, code: "TRY_AGAIN", title: "Busy", requestId: "r-1" };
    const fetchFn = vi.fn(async () => json(503, problem, "application/problem+json"));
    const { data, error } = await browserApi(fetchFn as unknown as typeof fetch, "http://localhost:3000").GET("/api/v1/shop-info");
    expect(data).toBeUndefined();
    expect((error as unknown as ApiError).code).toBe("TRY_AGAIN");
  });
});
