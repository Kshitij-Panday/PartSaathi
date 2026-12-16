package sos.repository.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * JPA entity representing a persistent compatibility relationship between a requested part and an alternative part.
 */
@Entity
@Table(
    name = "part_compatibilities",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_part_compat_pair",
            columnNames = {"requested_part_number", "alternative_part_number"}))
public class PartCompatibilityEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "requested_part_number", nullable = false, length = 80)
  private String requestedPartNumber;

  @Column(name = "alternative_part_number", nullable = false, length = 80)
  private String alternativePartNumber;

  @Column(name = "category", nullable = false, length = 40)
  private String category;

  @Column(name = "classification", nullable = false, length = 40)
  private String classification;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "specification_differences", columnDefinition = "jsonb")
  private List<SpecDifference> specificationDifferences = new ArrayList<>();

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "required_checks", columnDefinition = "jsonb")
  private List<String> requiredChecks = new ArrayList<>();

  @Column(name = "evidence_reference", length = 400)
  private String evidenceReference;

  @Column(name = "verification_status", nullable = false, length = 40)
  private String verificationStatus;

  @Column(name = "approval_required", nullable = false)
  private boolean approvalRequired;

  protected PartCompatibilityEntity() {}

  public PartCompatibilityEntity(
      String requestedPartNumber,
      String alternativePartNumber,
      String category,
      String classification,
      List<SpecDifference> specificationDifferences,
      List<String> requiredChecks,
      String evidenceReference,
      String verificationStatus,
      boolean approvalRequired) {
    this.requestedPartNumber = requestedPartNumber;
    this.alternativePartNumber = alternativePartNumber;
    this.category = category;
    this.classification = classification;
    this.specificationDifferences =
        specificationDifferences != null ? new ArrayList<>(specificationDifferences) : new ArrayList<>();
    this.requiredChecks =
        requiredChecks != null ? new ArrayList<>(requiredChecks) : new ArrayList<>();
    this.evidenceReference = evidenceReference;
    this.verificationStatus = verificationStatus;
    this.approvalRequired = approvalRequired;
  }

  public Integer getId() {
    return id;
  }

  public String getRequestedPartNumber() {
    return requestedPartNumber;
  }

  public String getAlternativePartNumber() {
    return alternativePartNumber;
  }

  public String getCategory() {
    return category;
  }

  public String getClassification() {
    return classification;
  }

  public List<SpecDifference> getSpecificationDifferences() {
    return specificationDifferences == null ? List.of() : specificationDifferences;
  }

  public List<String> getRequiredChecks() {
    return requiredChecks == null ? List.of() : requiredChecks;
  }

  public String getEvidenceReference() {
    return evidenceReference;
  }

  public String getVerificationStatus() {
    return verificationStatus;
  }

  public boolean isApprovalRequired() {
    return approvalRequired;
  }
}
