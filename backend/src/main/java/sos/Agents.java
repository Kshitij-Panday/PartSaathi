package sos;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import sos.service.part.PartExtractionResult;
import sos.service.part.PartNumberExtractor;

/** Owner: P3. Provides deterministic part extraction and future messaging integrations. */
@Component
public class Agents {

  private final PartNumberExtractor partNumberExtractor;

  public Agents() {
    this(new PartNumberExtractor());
  }

  @Autowired
  public Agents(PartNumberExtractor partNumberExtractor) {
    this.partNumberExtractor = partNumberExtractor;
  }

  public String parseRequest(String text) {
    return partNumberExtractor.extract(text).primaryPart();
  }

  public PartExtractionResult extractPartDetails(String text) {
    return partNumberExtractor.extract(text);
  }
  // TODO: readLabel(photo), cleanInventory(csv), notify(seller, message)
}
