# PartSaathi file history

The initial commit is the common baseline. A means added, M means modified and D means deleted. Each section compares its commit to the first parent. PR #1 produced no additional changes relative to its second parent.

## a024e5f · Initial PartSaathi development baseline

```text
A	.gitignore
A	API.md
A	FRONTEND_GUIDE.md
A	README.md
A	backend/Dockerfile
A	backend/pom.xml
A	backend/src/main/java/sos/Agents.java
A	backend/src/main/java/sos/App.java
A	backend/src/main/java/sos/config/WebConfig.java
A	backend/src/main/java/sos/controller/SosController.java
A	backend/src/main/java/sos/dto/request/CreateSosRequest.java
A	backend/src/main/java/sos/dto/request/SellerReplyRequest.java
A	backend/src/main/java/sos/dto/response/ErrorResponse.java
A	backend/src/main/java/sos/dto/response/OfferReplyResponse.java
A	backend/src/main/java/sos/dto/response/OfferSummaryResponse.java
A	backend/src/main/java/sos/dto/response/SosResponse.java
A	backend/src/main/java/sos/exception/GlobalExceptionHandler.java
A	backend/src/main/java/sos/model/Match.java
A	backend/src/main/java/sos/model/Offer.java
A	backend/src/main/java/sos/model/Seller.java
A	backend/src/main/java/sos/model/SosRequest.java
A	backend/src/main/java/sos/repository/OfferRepository.java
A	backend/src/main/java/sos/repository/SellerRepository.java
A	backend/src/main/java/sos/repository/SosRequestRepository.java
A	backend/src/main/java/sos/repository/memory/InMemoryOfferRepository.java
A	backend/src/main/java/sos/repository/memory/InMemorySellerRepository.java
A	backend/src/main/java/sos/repository/memory/InMemorySosRequestRepository.java
A	backend/src/main/java/sos/service/CredibilityService.java
A	backend/src/main/java/sos/service/MatchingService.java
A	backend/src/main/java/sos/service/OfferService.java
A	backend/src/main/java/sos/service/SosService.java
A	backend/src/main/resources/application.properties
A	frontend/index.html
A	frontend/package-lock.json
A	frontend/package.json
A	frontend/src/App.jsx
A	frontend/src/components/common/Button.jsx
A	frontend/src/components/common/ConfirmDialog.jsx
A	frontend/src/components/common/EmptyState.jsx
A	frontend/src/components/common/ErrorMessage.jsx
A	frontend/src/components/common/Icons.jsx
A	frontend/src/components/common/LoadingSpinner.jsx
A	frontend/src/components/common/StatusBadge.jsx
A	frontend/src/components/layout/AppLayout.jsx
A	frontend/src/components/layout/Sidebar.jsx
A	frontend/src/components/layout/Topbar.jsx
A	frontend/src/components/seller/SellerConsole.jsx
A	frontend/src/components/seller/SellerReplyCard.jsx
A	frontend/src/components/sos/OfferCard.jsx
A	frontend/src/components/sos/OfferList.jsx
A	frontend/src/components/sos/RequestTimeline.jsx
A	frontend/src/components/sos/SosForm.jsx
A	frontend/src/components/sos/SosRequestCard.jsx
A	frontend/src/hooks/useSos.js
A	frontend/src/main.jsx
A	frontend/src/pages/ActiveRequest.jsx
A	frontend/src/pages/ApiTesting.jsx
A	frontend/src/pages/Dashboard.jsx
A	frontend/src/pages/NewSos.jsx
A	frontend/src/pages/SellerConsolePage.jsx
A	frontend/src/services/apiClient.js
A	frontend/src/services/sosApi.js
A	frontend/src/styles/components.css
A	frontend/src/styles/global.css
A	frontend/src/styles/layout.css
A	frontend/src/styles/variables.css
A	frontend/vite.config.js
```

## 64802b5 · Add PostgreSQL persistence and Docker database setup

```text
A	.env.example
M	.gitignore
M	API.md
M	README.md
M	backend/pom.xml
A	backend/src/main/java/sos/repository/RequestSellerRepository.java
A	backend/src/main/java/sos/repository/jpa/JpaConfig.java
A	backend/src/main/java/sos/repository/jpa/JpaOfferRepository.java
A	backend/src/main/java/sos/repository/jpa/JpaRequestSellerRepository.java
A	backend/src/main/java/sos/repository/jpa/JpaSellerRepository.java
A	backend/src/main/java/sos/repository/jpa/JpaSosRequestRepository.java
A	backend/src/main/java/sos/repository/jpa/SellerDataSeeder.java
A	backend/src/main/java/sos/repository/jpa/SpringDataOfferRepository.java
A	backend/src/main/java/sos/repository/jpa/SpringDataRequestSellerRepository.java
A	backend/src/main/java/sos/repository/jpa/SpringDataSellerRepository.java
A	backend/src/main/java/sos/repository/jpa/SpringDataSosRequestRepository.java
A	backend/src/main/java/sos/repository/jpa/entity/InventoryItemEntity.java
A	backend/src/main/java/sos/repository/jpa/entity/OfferEntity.java
A	backend/src/main/java/sos/repository/jpa/entity/RequestSellerEntity.java
A	backend/src/main/java/sos/repository/jpa/entity/SellerEntity.java
A	backend/src/main/java/sos/repository/jpa/entity/SosMatchEntity.java
A	backend/src/main/java/sos/repository/jpa/entity/SosRequestEntity.java
M	backend/src/main/java/sos/repository/memory/InMemoryOfferRepository.java
A	backend/src/main/java/sos/repository/memory/InMemoryRequestSellerRepository.java
M	backend/src/main/java/sos/repository/memory/InMemorySellerRepository.java
M	backend/src/main/java/sos/repository/memory/InMemorySosRequestRepository.java
M	backend/src/main/java/sos/service/OfferService.java
M	backend/src/main/java/sos/service/SosService.java
A	backend/src/main/resources/application-memory.properties
M	backend/src/main/resources/application.properties
A	docker-compose.yml
```

## d51df41 · Add inventory and alternative part discovery

```text
M	.env.example
M	.gitignore
M	API.md
M	README.md
M	backend/src/main/java/sos/config/WebConfig.java
A	backend/src/main/java/sos/controller/InventoryController.java
A	backend/src/main/java/sos/controller/SosAlternativeController.java
A	backend/src/main/java/sos/dto/request/CreateInventoryRequest.java
A	backend/src/main/java/sos/dto/request/TechnicianDecisionRequest.java
A	backend/src/main/java/sos/dto/request/UpdateInventoryRequest.java
A	backend/src/main/java/sos/dto/response/AlternativeInventoryStockResponse.java
A	backend/src/main/java/sos/dto/response/InventoryAlternativesResponse.java
A	backend/src/main/java/sos/dto/response/InventoryItemResponse.java
A	backend/src/main/java/sos/dto/response/PartAlternativeResponse.java
A	backend/src/main/java/sos/dto/response/SosAlternativeMatchResponse.java
A	backend/src/main/java/sos/dto/response/SosAlternativesResponse.java
A	backend/src/main/java/sos/dto/response/SpecDifferenceResponse.java
M	backend/src/main/java/sos/exception/GlobalExceptionHandler.java
A	backend/src/main/java/sos/model/CompatibilityClassification.java
A	backend/src/main/java/sos/model/InventoryItem.java
M	backend/src/main/java/sos/model/Match.java
A	backend/src/main/java/sos/model/PartCategory.java
A	backend/src/main/java/sos/model/PartCompatibility.java
A	backend/src/main/java/sos/model/PartSpecDifference.java
A	backend/src/main/java/sos/model/TechnicianDecision.java
A	backend/src/main/java/sos/repository/InventoryRepository.java
A	backend/src/main/java/sos/repository/PartCompatibilityRepository.java
A	backend/src/main/java/sos/repository/SosMatchRepository.java
A	backend/src/main/java/sos/repository/jpa/JpaInventoryRepository.java
A	backend/src/main/java/sos/repository/jpa/JpaPartCompatibilityRepository.java
M	backend/src/main/java/sos/repository/jpa/JpaSellerRepository.java
A	backend/src/main/java/sos/repository/jpa/JpaSosMatchRepository.java
M	backend/src/main/java/sos/repository/jpa/JpaSosRequestRepository.java
M	backend/src/main/java/sos/repository/jpa/SellerDataSeeder.java
A	backend/src/main/java/sos/repository/jpa/SpringDataInventoryRepository.java
A	backend/src/main/java/sos/repository/jpa/SpringDataPartCompatibilityRepository.java
M	backend/src/main/java/sos/repository/jpa/SpringDataRequestSellerRepository.java
A	backend/src/main/java/sos/repository/jpa/SpringDataSosMatchRepository.java
M	backend/src/main/java/sos/repository/jpa/SpringDataSosRequestRepository.java
M	backend/src/main/java/sos/repository/jpa/entity/InventoryItemEntity.java
A	backend/src/main/java/sos/repository/jpa/entity/PartCompatibilityEntity.java
M	backend/src/main/java/sos/repository/jpa/entity/SosMatchEntity.java
A	backend/src/main/java/sos/repository/jpa/entity/SpecDifference.java
A	backend/src/main/java/sos/repository/memory/InMemoryInventoryRepository.java
A	backend/src/main/java/sos/repository/memory/InMemoryPartCompatibilityRepository.java
A	backend/src/main/java/sos/repository/memory/InMemorySosMatchRepository.java
M	backend/src/main/java/sos/repository/memory/InMemorySosRequestRepository.java
A	backend/src/main/java/sos/service/AlternativeDiscoveryService.java
A	backend/src/main/java/sos/service/InventoryService.java
M	backend/src/main/java/sos/service/MatchingService.java
M	backend/src/main/java/sos/service/OfferService.java
A	frontend/.env.example
M	frontend/src/App.jsx
M	frontend/src/components/common/Icons.jsx
A	frontend/src/components/inventory/AlternativeComparison.jsx
A	frontend/src/components/inventory/InventoryCard.jsx
A	frontend/src/components/inventory/InventoryForm.jsx
A	frontend/src/components/inventory/InventorySearch.jsx
A	frontend/src/components/inventory/InventoryTable.jsx
A	frontend/src/components/inventory/StockStatusBadge.jsx
M	frontend/src/components/layout/Sidebar.jsx
M	frontend/src/components/layout/Topbar.jsx
M	frontend/src/components/seller/SellerConsole.jsx
M	frontend/src/components/seller/SellerReplyCard.jsx
M	frontend/src/components/sos/OfferCard.jsx
M	frontend/src/components/sos/OfferList.jsx
M	frontend/src/components/sos/RequestTimeline.jsx
M	frontend/src/components/sos/SosForm.jsx
M	frontend/src/components/sos/SosRequestCard.jsx
A	frontend/src/config/appMode.js
M	frontend/src/hooks/useSos.js
M	frontend/src/pages/ActiveRequest.jsx
M	frontend/src/pages/Dashboard.jsx
A	frontend/src/pages/InventoryPage.jsx
A	frontend/src/pages/InventorySearchPage.jsx
M	frontend/src/pages/NewSos.jsx
M	frontend/src/pages/SellerConsolePage.jsx
M	frontend/src/services/apiClient.js
A	frontend/src/services/inventoryApi.js
A	frontend/src/utils/routeLabel.js
```

## 15ea24b · Add deterministic Java part-number extraction and tests

```text
M	backend/pom.xml
M	backend/src/main/java/sos/Agents.java
A	backend/src/main/java/sos/service/part/PartExtractionConfig.java
A	backend/src/main/java/sos/service/part/PartExtractionResult.java
A	backend/src/main/java/sos/service/part/PartNumberExtractor.java
A	backend/src/test/java/sos/AgentsCompatibilityTest.java
A	backend/src/test/java/sos/service/part/PartNumberExtractorTest.java
```

## 891eb02 · Add lazy-loaded PaddleOCR SOS label scanner and tests

```text
M	frontend/package-lock.json
M	frontend/package.json
M	frontend/src/App.jsx
A	frontend/src/components/sos/PartLabelOcrInput.jsx
M	frontend/src/components/sos/SosForm.jsx
A	frontend/src/pages/OcrSpike.jsx
A	frontend/src/services/ocrService.js
A	frontend/src/services/partCandidateExtractor.js
A	frontend/tests/ocrPhase4.test.js
M	frontend/vite.config.js
```

## eaeff2a · Add WhatsApp Cloud API W1 integration foundation

```text
A	backend/src/main/java/sos/whatsapp/config/WhatsAppConfig.java
A	backend/src/main/java/sos/whatsapp/config/WhatsAppProperties.java
A	backend/src/main/java/sos/whatsapp/reply/InboundReplyDecision.java
A	backend/src/main/java/sos/whatsapp/reply/InboundSellerReplyParser.java
A	backend/src/main/java/sos/whatsapp/reply/NoOpSellerReplyRouter.java
A	backend/src/main/java/sos/whatsapp/reply/ParsedSellerReply.java
A	backend/src/main/java/sos/whatsapp/reply/SellerReplyRoutingBoundary.java
A	backend/src/main/java/sos/whatsapp/service/HttpWhatsAppClient.java
A	backend/src/main/java/sos/whatsapp/service/PhoneNumberNormalizer.java
A	backend/src/main/java/sos/whatsapp/service/WhatsAppClient.java
A	backend/src/main/java/sos/whatsapp/service/WhatsAppNotificationService.java
A	backend/src/main/java/sos/whatsapp/service/WhatsAppSendResult.java
A	backend/src/main/java/sos/whatsapp/webhook/WhatsAppSignatureVerifier.java
A	backend/src/main/java/sos/whatsapp/webhook/WhatsAppWebhookController.java
A	backend/src/main/java/sos/whatsapp/webhook/WhatsAppWebhookProcessor.java
M	backend/src/main/resources/application.properties
A	backend/src/test/java/sos/whatsapp/InboundSellerReplyParserTest.java
A	backend/src/test/java/sos/whatsapp/WhatsAppNotificationServiceTest.java
A	backend/src/test/java/sos/whatsapp/WhatsAppWebhookControllerTest.java
```

## 190dd9b · PR #1 merge

First parent a024e5f. The merged tree matches d51df41 byte for byte. The combined inventory and persistence delta appears in the [branch audit](audit.md).
