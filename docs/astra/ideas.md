# Six workshop experiments beyond the current roadmap

Pilot targets and resource budgets below are proposals. None are measured outcomes. Start with the first experiment after existing fixes pass because it can run entirely in the offer screen.

## 1. Show when paying more could save money

Current offers have no ETA. Ask the buyer to enter estimated arrival times and downtime cost per hour. Compare eligible quotes of ₹450 in 90 minutes and ₹650 in 30 minutes. At ₹500 per lost hour, paying ₹200 more could save ₹300 before fees and travel. [NIST’s maintenance study](https://www.nist.gov/publications/economics-manufacturing-machinery-maintenance-survey-and-analysis-us-costs-and-benefits) distinguishes repair expenses from production losses. Use the workshop’s own figures.

Keep estimates on-device and acceptance manual. Show no recommendation for missing times. Target 10 correct comparisons across 10 scenarios, including ties. Budget 5 kB compressed JavaScript and zero new requests.

## 2. Read the right number from a barcode

Scan a parts box before loading OCR. Display GS1 [01, the trade item number](https://ref.gs1.org/ai/01), [240, an additional manufacturer identifier](https://ref.gs1.org/ai/240), and [241, the customer’s part number](https://ref.gs1.org/ai/241) separately. A technician confirms the catalogue match. Keep customer codes private and reject ambiguous field boundaries.

[Browser support varies](https://developer.mozilla.org/en-US/docs/Web/API/BarcodeDetector). Use HTTPS, [check native support](https://developer.chrome.com/docs/capabilities/shape-detection) and query `getSupportedFormats()`. Keep manual entry and optional OCR available. Target zero swapped fields across 30 fixtures and no OCR downloads on successful scans. Budget one still image at a time and no new server process.

## 3. Put repeat orders on the machine

Scan a workshop pump’s QR code. Choose the drive-end bearing from a technician-maintained list and review the exact suffix. Use an opaque workshop ID or existing [GS1 asset identifier](https://ref.gs1.org/ai/8004). Show the revision date and require review after equipment changes. Keep the parts list behind authentication.

Compare 20 repeat requests against typing. Target 30% lower median entry time and zero incorrect suffixes. Budget one lookup under 4 kB per scan.

## 4. Let mechanics dictate in their own language

A mechanic dictates a Hindi or Marathi description using [BHASHINI’s transcription tool](https://bhashini.gov.in/product), pastes the transcript and confirms the code separately. Flag ambiguous characters such as O and 0. Explain external processing first and exclude sensitive workshop details.

Test 20 noisy and quiet samples with consenting speakers. Target faster median entry than typing without more identifier errors. Budget zero audio storage in PartSaathi and no new model or API.

## 5. Check bearing packaging at pickup

For supported brands, link to the [World Bearing Association’s app](https://www.stopfakebearings.com/). The receiver records the displayed outcome. Escalate warnings to the manufacturer. Treat missing codes as inconclusive. Avoid automatic seller penalties or authenticity guarantees.

Test four simulated outcomes. Every warning should surface the manufacturer follow-up. Budget one status and timestamp per receipt, with no uploaded images or serial numbers.

## 6. Send the rider to the loading gate

Two entrances share one postal PIN. The buyer picks the goods gate using [India Post’s DIGIPIN](https://www.indiapost.gov.in/digipin), adds a landmark and confirms the handoff point. Share the precise code only with the assigned rider after acceptance. Remove access at closure. Keep manual directions available.

Compare 10 paired pickups against ordinary addresses. Target fewer clarification calls and zero unauthorized location reads. Budget one record under 1 kB per trip and no live GPS stream.
