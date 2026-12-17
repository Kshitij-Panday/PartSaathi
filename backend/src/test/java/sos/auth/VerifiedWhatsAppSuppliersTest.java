package sos.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class VerifiedWhatsAppSuppliersTest {
  private final AccountStore accounts = mock(AccountStore.class);
  private final String number = "15550100001";

  @Test
  void verifiedMappingRequiresCurrentSupplierRoleAndExactAccount() {
    when(accounts.find("vendor")).thenReturn(new AccountStore.Account("vendor", "supplier", 9, ""));
    var directory = new VerifiedWhatsAppSuppliers(accounts, "9:vendor:" + number);
    assertEquals(Optional.of(9), directory.sellerFor(number));
    assertEquals(Optional.of(number), directory.phoneFor(9));
    assertTrue(directory.phoneFor(8).isEmpty());
    assertTrue(directory.sellerFor("15550100002").isEmpty());
    when(accounts.find("vendor")).thenReturn(new AccountStore.Account("vendor", "buyer", 9, ""));
    assertTrue(directory.sellerFor(number).isEmpty());
    when(accounts.find("vendor")).thenReturn(new AccountStore.Account("vendor", "supplier", 10, ""));
    assertTrue(directory.phoneFor(9).isEmpty());
  }

  @Test
  void missingOrAmbiguousBindingsDisableRouting() {
    when(accounts.find("vendor")).thenReturn(new AccountStore.Account("vendor", "supplier", 9, ""));
    for (String suffix : new String[]{",8:other:" + number, ",9:other:15550100002",
        ",8:vendor:15550100002", ",invalid"}) {
      var directory = new VerifiedWhatsAppSuppliers(accounts, "9:vendor:" + number + suffix);
      assertTrue(directory.phoneFor(9).isEmpty());
      assertTrue(directory.sellerFor(number).isEmpty());
    }
    var missing = new VerifiedWhatsAppSuppliers(accounts, "9:unregistered:" + number);
    assertTrue(missing.sellerFor(number).isEmpty());
  }
}
