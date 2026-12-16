import { ApiError, apiRequest } from "./apiClient.js";

function validatePositiveId(value, label) {
  const numeric = Number(value);
  if (!Number.isInteger(numeric) || numeric <= 0) {
    throw new ApiError(`Enter a valid positive numeric ${label}.`, { status: 0 });
  }
  return numeric;
}

export async function createInventoryItem({
  sellerId,
  partNumber,
  manufacturer,
  description,
  category,
  quantity,
  price,
  specifications,
}) {
  const numericSeller = validatePositiveId(sellerId, "seller ID");
  const trimmedPart = typeof partNumber === "string" ? partNumber.trim() : "";
  if (!trimmedPart) {
    throw new ApiError("Part number is required.", { status: 0 });
  }

  const numericQty = Number(quantity);
  if (!Number.isInteger(numericQty) || numericQty < 0) {
    throw new ApiError("Quantity must be a non-negative integer.", { status: 0 });
  }

  let numericPrice = null;
  if (price !== "" && price !== null && price !== undefined) {
    numericPrice = Number(price);
    if (!Number.isFinite(numericPrice) || numericPrice < 0) {
      throw new ApiError("Price cannot be negative.", { status: 0 });
    }
  }

  return apiRequest("/inventory", {
    method: "POST",
    body: {
      sellerId: numericSeller,
      partNumber: trimmedPart,
      manufacturer: manufacturer?.trim() || null,
      description: description?.trim() || null,
      category: category || "OTHER",
      quantity: numericQty,
      price: numericPrice,
      specifications: specifications || {},
    },
  });
}

export async function getSellerInventory(sellerId, { includeInactive = false } = {}) {
  const numericSeller = validatePositiveId(sellerId, "seller ID");
  const query = includeInactive ? "?includeInactive=true" : "";
  return apiRequest(`/inventory/seller/${numericSeller}${query}`, { method: "GET" });
}

export async function searchInventory(partNumber) {
  const trimmed = typeof partNumber === "string" ? partNumber.trim() : "";
  if (!trimmed) {
    throw new ApiError("Enter a part number to search.", { status: 0 });
  }
  const encoded = encodeURIComponent(trimmed);
  return apiRequest(`/inventory/search?partNumber=${encoded}`, { method: "GET" });
}

export async function getInventoryItem(id) {
  const numericId = validatePositiveId(id, "inventory item ID");
  return apiRequest(`/inventory/${numericId}`, { method: "GET" });
}

export async function updateInventoryItem(id, payload) {
  const numericId = validatePositiveId(id, "inventory item ID");
  if (payload.quantity !== undefined && payload.quantity !== null) {
    const qty = Number(payload.quantity);
    if (!Number.isInteger(qty) || qty < 0) {
      throw new ApiError("Quantity must be a non-negative integer.", { status: 0 });
    }
  }
  if (payload.price !== undefined && payload.price !== null && payload.price !== "") {
    const p = Number(payload.price);
    if (!Number.isFinite(p) || p < 0) {
      throw new ApiError("Price cannot be negative.", { status: 0 });
    }
  }
  return apiRequest(`/inventory/${numericId}`, {
    method: "PATCH",
    body: payload,
  });
}

export async function deactivateInventoryItem(id) {
  const numericId = validatePositiveId(id, "inventory item ID");
  return apiRequest(`/inventory/${numericId}`, { method: "DELETE" });
}

export async function getInventoryAlternatives(partNumber) {
  const trimmed = typeof partNumber === "string" ? partNumber.trim() : "";
  if (!trimmed) {
    throw new ApiError("Enter a part number to discover alternatives.", { status: 0 });
  }
  const encoded = encodeURIComponent(trimmed);
  return apiRequest(`/inventory/alternatives?partNumber=${encoded}`, { method: "GET" });
}

export async function getSosAlternatives(sosId) {
  const numericSosId = validatePositiveId(sosId, "SOS request ID");
  return apiRequest(`/sos/${numericSosId}/alternatives`, { method: "GET" });
}

export async function submitTechnicianDecision(sosId, matchId, { decision, notes }) {
  const numericSosId = validatePositiveId(sosId, "SOS request ID");
  const numericMatchId = validatePositiveId(matchId, "match ID");
  return apiRequest(`/sos/${numericSosId}/matches/${numericMatchId}/decision`, {
    method: "POST",
    body: {
      decision,
      notes: notes?.trim() || null,
    },
  });
}
