package sos.whatsapp.service;

import java.util.List;

/**
 * Domain event published when a wave of eligible sellers is unlocked for an SOS request.
 */
public record SosWaveUnlockedEvent(
    int sosId, String publicRef, String partDescription, int waveNumber, List<Integer> sellerIds) {}
