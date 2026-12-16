export function resolveOfferRouteDisplay(offer, alternativeMatch) {
  if (!offer) {
    return { label: "—", badge: "neutral", cardClass: "" };
  }
  if (offer.route === "exact") {
    return { label: "Exact Part Match", badge: "exact", cardClass: "route-exact" };
  }
  if (offer.route === "repair") {
    return { label: "Repair Shop", badge: "repair", cardClass: "route-repair" };
  }
  if (offer.route === "equivalent") {
    if (alternativeMatch?.classification === "VERIFIED_EQUIVALENT") {
      return {
        label: "Verified Equivalent",
        badge: "equivalent",
        cardClass: "route-equivalent",
      };
    }
    if (alternativeMatch?.technicianDecision === "APPROVE") {
      return {
        label: "Technician-Approved Potential Alternative",
        badge: "equivalent",
        cardClass: "route-equivalent",
      };
    }
    return {
      label: "Potential Functional Alternative",
      badge: "demo",
      cardClass: "route-equivalent",
    };
  }
  return { label: offer.route, badge: "neutral", cardClass: "" };
}

export function indexAlternativesBySeller(alternativesResponse) {
  const map = {};
  for (const match of alternativesResponse?.matches || []) {
    map[match.sellerId] = match;
  }
  return map;
}
