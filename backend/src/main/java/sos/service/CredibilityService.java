package sos.service;

import org.springframework.stereotype.Service;
import sos.model.Seller;

/**
 * Computes seller credibility scores and buyer platform fee tiers.
 */
@Service
public class CredibilityService {

  public double calculateCredibility(Seller seller) {
    double reliability = (seller.getHelped() + 2.0) / (seller.getAsked() + 4); // new sellers start at 0.5
    double give = Math.min(1, (seller.getHelped() + 1.0) / (seller.getTaken() + 1)); // take-only lowers this
    return Math.round((0.7 * reliability + 0.3 * give) * 100) / 100.0;
  }

  public int calculateFeePercent(Seller seller) { // low credibility pays more, nobody is blocked
    double credibility = calculateCredibility(seller);
    return credibility >= 0.7 ? 2 : credibility >= 0.45 ? 5 : 8;
  }
}
