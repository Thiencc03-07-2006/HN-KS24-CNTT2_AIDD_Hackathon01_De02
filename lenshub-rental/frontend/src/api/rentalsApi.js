async function parseResponse(res) {
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export async function fetchHealth() {
  return parseResponse(await fetch("/api/health"));
}

export async function fetchDevices() {
  return parseResponse(await fetch("/api/devices"));
}

export async function fetchRentals({ status = "", category = "", date = "" } = {}) {
  const params = new URLSearchParams();
  if (status) params.set("status", status);
  if (category) params.set("category", category);
  if (date) params.set("date", date);
  const query = params.toString();
  return parseResponse(await fetch(`/api/rentals${query ? `?${query}` : ""}`));
}

export async function fetchRentalDetail(id) {
  return parseResponse(await fetch(`/api/rentals/${id}`));
}

export async function createRental(payload) {
  return parseResponse(
    await fetch("/api/rentals", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function pickUpRental(id) {
  return parseResponse(
    await fetch(`/api/rentals/${id}/pickup`, {
      method: "POST",
    })
  );
}

export async function extendRental(id, newEndDate) {
  return parseResponse(
    await fetch(`/api/rentals/${id}/extend`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ newEndDate }),
    })
  );
}

export async function returnRental(id, damageFeeRaw) {
  const trimmed = String(damageFeeRaw ?? "").trim();
  const payload = {};
  if (trimmed !== "") {
    if (/^-?\d+$/.test(trimmed)) {
      payload.damageFee = Number(trimmed);
    } else {
      payload.damageFee = trimmed;
    }
  }
  return parseResponse(
    await fetch(`/api/rentals/${id}/return`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function fetchReturnReport(from, to) {
  const params = new URLSearchParams();
  if (from) params.set("from", from);
  if (to) params.set("to", to);
  const query = params.toString();
  return parseResponse(await fetch(`/api/rentals/report${query ? `?${query}` : ""}`));
}
