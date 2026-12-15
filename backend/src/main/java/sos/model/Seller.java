package sos.model;

import java.util.Set;

/**
 * Domain model representing a factory, dealer, or repair shop seller.
 */
public class Seller {
  private final int id;
  private final int km;
  private final String name;
  private final String kind;
  private int helped;
  private int asked;
  private int taken;
  private final Set<String> stock;

  public Seller(int id, String name, String kind, int km, int helped, int asked, int taken, String... stock) {
    this(id, name, kind, km, helped, asked, taken, Set.of(stock));
  }

  public Seller(int id, String name, String kind, int km, int helped, int asked, int taken, Set<String> stock) {
    this.id = id;
    this.name = name;
    this.kind = kind;
    this.km = km;
    this.helped = helped;
    this.asked = asked;
    this.taken = taken;
    this.stock = Set.copyOf(stock);
  }

  public int getId() {
    return id;
  }

  public int getKm() {
    return km;
  }

  public String getName() {
    return name;
  }

  public String getKind() {
    return kind;
  }

  public int getHelped() {
    return helped;
  }

  public int getAsked() {
    return asked;
  }

  public int getTaken() {
    return taken;
  }

  public Set<String> getStock() {
    return stock;
  }

  public void incrementHelped() {
    this.helped++;
  }

  public void incrementAsked() {
    this.asked++;
  }

  public void incrementTaken() {
    this.taken++;
  }
}
