package sos.auth;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import sos.model.Seller;
import sos.repository.SellerRepository;

@Component
class AccountStore {
  record Account(String username, String role, int sellerId, String passwordHash) {}
  record Assignment(int requestId, String technician, String owner, Instant expires) {}
  record Review(int requestId, int matchId, String technician, String decision, Instant at) {}

  private final SellerRepository sellers;
  private final JdbcTemplate db;
  private final TransactionTemplate transactions;
  private final Map<String, Account> accounts = new ConcurrentHashMap<>();
  private final Map<String, RegistrationContact> contacts = new HashMap<>();
  private final Map<Integer, Assignment> assignments = new ConcurrentHashMap<>();
  private final List<Review> reviews = new ArrayList<>();

  AccountStore(SellerRepository sellers, ObjectProvider<JdbcTemplate> jdbc,
      ObjectProvider<TransactionTemplate> tx,
      @Value("${partsaathi.initialize-tables:true}") boolean initializeTables) {
    this.sellers = sellers;
    db = jdbc.getIfAvailable();
    transactions = tx.getIfAvailable();
    if (db != null) {
      Objects.requireNonNull(transactions);
      // These JDBC-only tables are outside Hibernate's schema validation.
      if (!initializeTables) {
        validateAccounts();
        db.execute("select request_id, technician, assigned_by, expires_at from auth_assignments where false");
        db.execute("select request_id, match_id, technician, decision, decided_at from auth_reviews where false");
        return;
      }
      db.execute("""
          create table if not exists auth_accounts (
            username varchar(32) primary key, role varchar(16) not null,
            seller_id integer unique, password_hash varchar(128) not null,
            email varchar(254) unique, mobile varchar(16) unique)
          """);
      // Existing PostgreSQL installations must apply the reviewed additive migration first.
      validateAccounts();
      db.execute("""
          create table if not exists auth_assignments (
            request_id integer primary key, technician varchar(32) not null,
            assigned_by varchar(32) not null, expires_at bigint not null)
          """);
      db.execute("""
          create table if not exists auth_reviews (
            request_id integer not null, match_id integer not null, technician varchar(32) not null,
            decision varchar(16) not null, decided_at bigint not null)
          """);
    }
  }

  private void validateAccounts() {
    db.execute("select username, role, seller_id, password_hash, email, mobile from auth_accounts where false");
  }

  synchronized <T> T atomic(Supplier<T> action) {
    return db == null ? action.get() : transactions.execute(status -> action.get());
  }

  Account find(String name) {
    if (db == null) return accounts.get(name);
    return db.query("select role,seller_id,password_hash from auth_accounts where username=?",
        (rs, row) -> new Account(name, rs.getString(1), rs.getInt(2), rs.getString(3)), name)
        .stream().findFirst().orElse(null);
  }

  Account register(String name, String role, String hash, RegistrationContact contact) {
    return atomic(() -> {
      if (find(name) != null) throw new IllegalStateException("Username unavailable");
      if (db == null && contacts.values().stream().anyMatch(c ->
          (contact.email() != null && contact.email().equals(c.email()))
              || (contact.mobile() != null && contact.mobile().equals(c.mobile())))) {
        throw new IllegalStateException("Email or mobile number unavailable. Check your details or sign in.");
      }
      int id = 0;
      if (!role.equals("technician")) {
        int next = db == null ? sellers.findAll().stream().mapToInt(Seller::getId).max().orElse(0)+1 : 0;
        id = sellers.save(new Seller(next, "Member " + name,
            role.equals("supplier") ? "dealer" : "factory", 0, 0, 0, 0)).getId();
      }
      Account account = new Account(name, role, id, hash);
      if (db == null) {
        contacts.put(name, contact);
        accounts.put(name, account);
      } else if (db.update("""
          insert into auth_accounts(username,role,seller_id,password_hash,email,mobile)
          values(?,?,?,?,?,?) on conflict do nothing
          """, name, role, id == 0 ? null : id, hash, contact.email(), contact.mobile()) != 1) {
        // Roll back the seller insert too. Never echo a conflicting contact value.
        throw new IllegalStateException("Email or mobile number unavailable. Check your details or sign in.");
      }
      return account;
    });
  }

  Assignment assignment(int id) {
    if (db == null) return assignments.get(id);
    return db.query("select technician,assigned_by,expires_at from auth_assignments where request_id=?",
        (rs, row) -> new Assignment(id, rs.getString(1), rs.getString(2),
            Instant.ofEpochMilli(rs.getLong(3))), id).stream().findFirst().orElse(null);
  }

  void assign(Assignment a) {
    if (db == null) assignments.put(a.requestId(), a);
    else db.update("""
        insert into auth_assignments(request_id,technician,assigned_by,expires_at) values(?,?,?,?)
        on conflict(request_id) do update set technician=excluded.technician,
        assigned_by=excluded.assigned_by,expires_at=excluded.expires_at
        """, a.requestId(), a.technician(), a.owner(), a.expires().toEpochMilli());
  }

  void review(Review r) {
    if (db == null) reviews.add(r);
    else db.update("""
        insert into auth_reviews(request_id,match_id,technician,decision,decided_at) values(?,?,?,?,?)
        """, r.requestId(), r.matchId(), r.technician(), r.decision(), r.at().toEpochMilli());
  }
}
