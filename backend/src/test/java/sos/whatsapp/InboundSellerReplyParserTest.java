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
    assertNull(reply.sosId());
  }

  @Test
  void parsesYesWithPrice() {
    ParsedSellerReply simple = parser.parse("YES 450");
    assertEquals(InboundReplyDecision.YES, simple.decision());
    assertEquals(450.0, simple.price());

    ParsedSellerReply withCurrencyAndSos = parser.parse("SOS 12 yes Rs 475.50");
    assertEquals(InboundReplyDecision.YES, withCurrencyAndSos.decision());
    assertEquals(475.50, withCurrencyAndSos.price());
    assertEquals(12, withCurrencyAndSos.sosId());
  }

  @Test
  void parsesNoReply() {
    ParsedSellerReply reply = parser.parse("no");
    assertEquals(InboundReplyDecision.NO, reply.decision());
    assertNull(reply.price());

    ParsedSellerReply withSos = parser.parse("#5 NO");
    assertEquals(InboundReplyDecision.NO, withSos.decision());
    assertEquals(5, withSos.sosId());
  }

  @Test
  void marksInvalidOrZeroPriceRepliesAsUnrecognized() {
    assertEquals(InboundReplyDecision.UNRECOGNIZED, parser.parse("").decision());
    assertEquals(InboundReplyDecision.UNRECOGNIZED, parser.parse(null).decision());
    assertEquals(InboundReplyDecision.UNRECOGNIZED, parser.parse("YES 0").decision());
    assertEquals(InboundReplyDecision.UNRECOGNIZED, parser.parse("maybe later").decision());
  }
}
