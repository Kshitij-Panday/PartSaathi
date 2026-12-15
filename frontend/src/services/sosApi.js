import { ApiError, apiRequest } from "./apiClient.js";

function validateSosResponse(data, status) {
  if (
    !data ||
    typeof data.id !== "number" ||
    typeof data.part !== "string" ||
    !Array.isArray(data.offers)
  ) {
    throw new ApiError("Unexpected response shape from PartSaathi backend.", {
      status,
      payload: data,
    });
  }
  return data;
}

export async function createSos({ text, buyer } = {}) {
  const payload = { text: typeof text === "string" ? text.trim() : "" };
  if (buyer !== undefined && buyer !== null && buyer !== "") {
    payload.buyer = Number(buyer);
  }

  const result = await apiRequest("/sos", { method: "POST", body: payload });
  validateSosResponse(result.data, result.status);
  return result;
}

export async function getSosStatus(id) {
  const numericId = Number(id);
  if (!Number.isInteger(numericId) || numericId <= 0) {
    throw new ApiError("Enter a valid positive numeric SOS request ID.", { status: 0 });
  }

  const result = await apiRequest(`/sos/${numericId}`, { method: "GET" });
  validateSosResponse(result.data, result.status);
  return result;
}

export async function submitSellerReply(id, { seller, yes, price }) {
  const numericId = Number(id);
  const numericSeller = Number(seller);
  const numericPrice = yes ? Number(price) : 0;

  if (!Number.isInteger(numericId) || numericId <= 0) {
    throw new ApiError("Enter a valid positive numeric SOS request ID.", { status: 0 });
  }
  if (!Number.isInteger(numericSeller) || numericSeller <= 0) {
    throw new ApiError("Select a valid seller ID.", { status: 0 });
  }
  if (yes && (!Number.isFinite(numericPrice) || numericPrice <= 0)) {
    throw new ApiError("Enter a valid positive quote price when replying Yes.", { status: 0 });
  }

  const result = await apiRequest(`/sos/${numericId}/reply`, {
    method: "POST",
    body: {
      seller: numericSeller,
      yes: Boolean(yes),
      price: numericPrice,
    },
  });
  validateSosResponse(result.data, result.status);
  return result;
}

export async function acceptOffer(id, sellerId) {
  const numericId = Number(id);
  const numericSeller = Number(sellerId);

  if (!Number.isInteger(numericId) || numericId <= 0) {
    throw new ApiError("Enter a valid positive numeric SOS request ID.", { status: 0 });
  }
  if (!Number.isInteger(numericSeller) || numericSeller <= 0) {
    throw new ApiError("Select a valid seller ID to accept.", { status: 0 });
  }

  const result = await apiRequest(`/sos/${numericId}/accept/${numericSeller}`, {
    method: "POST",
  });
  validateSosResponse(result.data, result.status);
  return result;
}
