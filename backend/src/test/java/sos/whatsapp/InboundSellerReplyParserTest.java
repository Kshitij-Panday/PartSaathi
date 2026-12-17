package sos.whatsapp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import sos.whatsapp.reply.InboundReplyDecision;
import sos.whatsapp.reply.InboundSellerReplyParser;
import sos.whatsapp.reply.ParsedSellerReply;

class InboundSellerReplyParserTest {

  private final InboundSellerReplyParser parser = new InboundSellerReplyParser();

  @Test
  void parsesYesWithoutPrice() {
    ParsedSellerReply reply = parser.parse("  yes  ");
    assertEquals(InboundReplyDecision.YES, reply.decision());
    assertNull(reply.price());
    assertNull(reply.publicRef());
  }

  @Test
  void parsesYesWithPriceAndPublicRef() {
    ParsedSellerReply simple = parser.parse("YES 450");
    assertEquals(InboundReplyDecision.YES, simple.decision());
    assertEquals(450.0, simple.price());

    ParsedSellerReply withRef = parser.parse("YES 500 #PS-K7M2");
    assertEquals(InboundReplyDecision.YES, withRef.decision());
    assertEquals(500.0, withRef.price());
    assertEquals("PS-K7M2", withRef.publicRef());

    ParsedSellerReply withCurrencyAndRef = parser.parse("#PS-A9B3 yes Rs 475.50");
    assertEquals(InboundReplyDecision.YES, withCurrencyAndRef.decision());
    assertEquals(475.50, withCurrencyAndRef.price());
    assertEquals("PS-A9B3", withCurrencyAndRef.publicRef());
  }

  @Test
  void parsesNoReplyWithAndWithoutPublicRef() {
    ParsedSellerReply reply = parser.parse("no");
    assertEquals(InboundReplyDecision.NO, reply.decision());
    assertNull(reply.price());

    ParsedSellerReply withRef = parser.parse("NO #PS-K7M2");
    assertEquals(InboundReplyDecision.NO, withRef.decision());
    assertEquals("PS-K7M2", withRef.publicRef());
  }

  @Test
  void marksInvalidOrZeroPriceRepliesAsUnrecognized() {
    assertEquals(InboundReplyDecision.UNRECOGNIZED, parser.parse("").decision());
    assertEquals(InboundReplyDecision.UNRECOGNIZED, parser.parse(null).decision());
    assertEquals(InboundReplyDecision.UNRECOGNIZED, parser.parse("YES 0").decision());
    assertEquals(InboundReplyDecision.UNRECOGNIZED, parser.parse("maybe later").decision());
  }
}
