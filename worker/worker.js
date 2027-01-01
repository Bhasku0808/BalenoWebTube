// plan: [price in paise, days]; 0 days = lifetime
const PLANS = { day: [1900, 1], week: [4900, 7], month: [14900, 30], lifetime: [49900, 0] };
const json = (body, status = 200) => Response.json(body, { status });

async function validSignature(secret, body, hex) {
  if (!/^[a-f0-9]{64}$/.test(hex || "")) return false;
  const enc = new TextEncoder();
  const key = await crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["verify"]);
  const sig = new Uint8Array(hex.match(/../g).map((h) => parseInt(h, 16)));
  return crypto.subtle.verify("HMAC", key, sig, enc.encode(body));
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const id = url.searchParams.get("device_id") || "";
    const validId = /^[a-f0-9]{64}$/.test(id);

    if (request.method === "GET" && url.pathname === "/pay") {
      const plan = url.searchParams.get("plan");
      if (!validId || !Object.hasOwn(PLANS, plan)) return json({ error: "bad request" }, 400);
      const res = await fetch("https://api.razorpay.com/v1/payment_links", {
        method: "POST",
        headers: {
          Authorization: "Basic " + btoa(`${env.RAZORPAY_KEY_ID}:${env.RAZORPAY_KEY_SECRET}`),
          "Content-Type": "application/json",
        },
        body: JSON.stringify({ amount: PLANS[plan][0], currency: "INR", description: `CarCast ${plan}`, notes: { device_id: id, plan } }),
      });
      if (!res.ok) return json({ error: "razorpay" }, 502);
      return Response.redirect((await res.json()).short_url, 302);
    }

    if (request.method === "POST" && url.pathname === "/webhook/razorpay") {
      const body = await request.text();
      if (!(await validSignature(env.RAZORPAY_WEBHOOK_SECRET, body, request.headers.get("x-razorpay-signature"))))
        return json({ error: "signature" }, 401);
      const event = JSON.parse(body);
      if (event.event !== "payment_link.paid") return json({ ok: true });
      const device = event.payload.payment_link.entity.notes?.device_id;
      const payment = event.payload.payment.entity;
      const plan = Object.keys(PLANS).find((k) => PLANS[k][0] === payment.amount);
      if (!device || !plan) return json({ error: "unknown payment" }, 400);
      if (await env.LICENSES.get(`pay:${payment.id}`)) return json({ ok: true });

      const old = await env.LICENSES.get(`dev:${device}`, "json");
      const days = PLANS[plan][1];
      const record = old?.expires_at === "LIFETIME" || !days
        ? { plan: "lifetime", expires_at: "LIFETIME" }
        : { plan, expires_at: Math.max(Date.now(), old?.expires_at || 0) + days * 86400000 };
      await env.LICENSES.put(`dev:${device}`, JSON.stringify(record));
      await env.LICENSES.put(`pay:${payment.id}`, "1");
      return json({ ok: true });
    }

    if (request.method === "GET" && url.pathname === "/verify") {
      if (!validId) return json({ error: "bad request" }, 400);
      const record = await env.LICENSES.get(`dev:${id}`, "json");
      const active = !!record && (record.expires_at === "LIFETIME" || record.expires_at > Date.now());
      return json({ active, plan: record?.plan ?? null, expires_at: record?.expires_at ?? null });
    }

    return json({ error: "not found" }, 404);
  },
};
