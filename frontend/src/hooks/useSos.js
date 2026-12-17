import { useCallback, useEffect, useRef, useState } from "react";
import { ApiError } from "../services/apiClient.js";
import { getSosAlternatives as getSosAlternativesApi } from "../services/inventoryApi.js";
import {
  acceptOffer as acceptOfferApi,
  createSos as createSosApi,
  getSosStatus as getSosStatusApi,
  submitSellerReply as submitSellerReplyApi,
} from "../services/sosApi.js";

const SESSION_KEY = "partsaathi_active_sos_id";
const POLL_INTERVAL_MS = 3000;

function saveSessionRequestId(id) {
  try {
    if (id != null) {
      sessionStorage.setItem(SESSION_KEY, String(id));
    } else {
      sessionStorage.removeItem(SESSION_KEY);
    }
  } catch {
    // Ignore storage unavailability in restricted browser contexts.
  }
}

function readSessionRequestId() {
  try {
    const raw = sessionStorage.getItem(SESSION_KEY);
    const parsed = raw ? Number(raw) : null;
    return Number.isInteger(parsed) && parsed > 0 ? parsed : null;
  } catch {
    return null;
  }
}

export function useSos() {
  const [activeRequest, setActiveRequest] = useState(null);
  const [activeAlternatives, setActiveAlternatives] = useState(null);
  const [alternativesLoading, setAlternativesLoading] = useState(false);
  const [alternativesError, setAlternativesError] = useState("");
  const [sessionRequests, setSessionRequests] = useState([]);
  const [loading, setLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");
  const [apiConnected, setApiConnected] = useState(null); // null = untested, true = confirmed, false = unreachable
  const [lastOperation, setLastOperation] = useState(null);
  const [autoPolling, setAutoPolling] = useState(true);

  const submittingRef = useRef(false);
  const alternativesInFlight = useRef(null);
  const activeRequestIdRef = useRef(null);
  const selectionSeqRef = useRef(0);
  const alternativesSeqRef = useRef(0);

  const syncAlternatives = useCallback(async (sosId) => {
    if (!sosId || activeRequestIdRef.current !== sosId) return;
    const seq = ++alternativesSeqRef.current;
    alternativesInFlight.current = sosId;
    setAlternativesLoading(true);
    setAlternativesError("");
    setActiveAlternatives((prev) => (prev?.sosId === sosId ? prev : null));
    try {
      const res = await getSosAlternativesApi(sosId);
      if (alternativesSeqRef.current !== seq || activeRequestIdRef.current !== sosId) {
        return null;
      }
      setActiveAlternatives(res.data);
      return res.data;
    } catch (err) {
      if (alternativesSeqRef.current !== seq || activeRequestIdRef.current !== sosId) {
        return null;
      }
      setActiveAlternatives(null);
      setAlternativesError(err?.message || "Failed to load spare-part alternatives.");
      return null;
    } finally {
      if (alternativesSeqRef.current === seq) {
        alternativesInFlight.current = null;
        setAlternativesLoading(false);
      }
    }
  }, []);

  const recordSuccess = useCallback((result, { setAsActive = true, polling = false } = {}) => {
    const sos = result.data;
    setApiConnected(true);
    setError("");
    setLastOperation({
      ok: true,
      method: result.method,
      path: result.path,
      status: result.status,
      data: sos,
      error: null,
      timestamp: result.timestamp,
    });

    if (setAsActive) {
      activeRequestIdRef.current = sos.id;
      setActiveRequest(sos);
      saveSessionRequestId(sos.id);
      // A slow alternatives read must get a chance to finish between status polls.
      if (!polling || sos.accepted != null || alternativesInFlight.current !== sos.id) {
        syncAlternatives(sos.id);
      }
    }

    setSessionRequests((prev) => {
      const nextEntry = {
        id: sos.id,
        part: sos.part,
        accepted: sos.accepted,
        offersCount: sos.offers.length,
        feePercent: sos.fee_percent,
        seconds: sos.seconds,
      };
      const idx = prev.findIndex((item) => item.id === sos.id);
      if (idx === -1) {
        return [nextEntry, ...prev];
      }
      const copy = [...prev];
      copy[idx] = nextEntry;
      return copy;
    });

    return sos;
  }, [syncAlternatives]);

  const recordError = useCallback((err, method, path) => {
    const message = err?.message || "An unexpected error occurred.";
    const status = err instanceof ApiError ? err.status : 0;
    if (err instanceof ApiError && err.isNetworkError) {
      setApiConnected(false);
    }
    setError(message);
    setLastOperation({
      ok: false,
      method,
      path,
      status,
      data: err instanceof ApiError ? err.payload : null,
      error: message,
      timestamp: new Date().toISOString(),
    });
  }, []);

  // Rehydrate current session request ID via GET /sos/{id} on mount (never creates duplicate SOS).
  useEffect(() => {
    const savedId = readSessionRequestId();
    if (!savedId) return;

    let cancelled = false;
    const seq = selectionSeqRef.current;
    setLoading(true);
    getSosStatusApi(savedId)
      .then((result) => {
        if (!cancelled && selectionSeqRef.current === seq) {
          recordSuccess(result, { setAsActive: true });
        }
      })
      .catch((err) => {
        if (cancelled || selectionSeqRef.current !== seq) return;
        if (err instanceof ApiError && err.status === 404) {
          // Backend was restarted (in-memory store cleared); drop stale session ID silently.
          saveSessionRequestId(null);
          return;
        }
        if (err instanceof ApiError && err.isNetworkError) {
          setApiConnected(false);
        }
      })
      .finally(() => {
        if (!cancelled && selectionSeqRef.current === seq) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [recordSuccess]);

  const refreshRequest = useCallback(
    async (id = activeRequestIdRef.current, { silent = false } = {}) => {
      if (!id) return null;
      if (silent && activeRequestIdRef.current !== id) return null;
      const seq = silent ? selectionSeqRef.current : ++selectionSeqRef.current;
      if (!silent) setLoading(true);
      try {
        const result = await getSosStatusApi(id);
        if (selectionSeqRef.current !== seq || (silent && activeRequestIdRef.current !== id)) {
          return null;
        }
        return recordSuccess(result, { setAsActive: true });
      } catch (err) {
        if (selectionSeqRef.current !== seq || (silent && activeRequestIdRef.current !== id)) {
          return null;
        }
        recordError(err, "GET", `/sos/${id}`);
        throw err;
      } finally {
        if (!silent && selectionSeqRef.current === seq) setLoading(false);
      }
    },
    [recordError, recordSuccess]
  );

  // Poll GET /sos/{id} only while request is active (not accepted) and autoPolling is enabled.
  useEffect(() => {
    const polledId = activeRequest?.id;
    if (loading || !polledId || activeRequest?.accepted != null || !autoPolling) {
      return undefined;
    }

    let cancelled = false;
    let inFlight = false;
    const intervalId = setInterval(async () => {
      if (inFlight || submittingRef.current) return;
      const seq = selectionSeqRef.current;
      inFlight = true;
      try {
        const result = await getSosStatusApi(polledId);
        if (cancelled || selectionSeqRef.current !== seq || activeRequestIdRef.current !== polledId) {
          return;
        }
        recordSuccess(result, { polling: true });
      } catch (err) {
        if (cancelled || selectionSeqRef.current !== seq || activeRequestIdRef.current !== polledId) {
          return;
        }
        recordError(err, "GET", `/sos/${polledId}`);
      } finally {
        inFlight = false;
      }
    }, POLL_INTERVAL_MS);

    return () => {
      cancelled = true;
      clearInterval(intervalId);
    };
  }, [activeRequest?.id, activeRequest?.accepted, autoPolling, loading, recordError, recordSuccess]);

  const createSos = useCallback(
    async ({ text, buyer } = {}) => {
      if (submittingRef.current) return null;
      const seq = ++selectionSeqRef.current;
      setLoading(false);
      submittingRef.current = true;
      setSubmitting(true);
      try {
        const result = await createSosApi({ text, buyer });
        if (selectionSeqRef.current !== seq) return null;
        return recordSuccess(result, { setAsActive: true });
      } catch (err) {
        if (selectionSeqRef.current === seq) {
          recordError(err, "POST", "/sos");
        }
        throw err;
      } finally {
        submittingRef.current = false;
        setSubmitting(false);
      }
    },
    [recordError, recordSuccess]
  );

  const submitReply = useCallback(
    async (id, { seller, yes, price }) => {
      if (submittingRef.current) return null;
      const seq = selectionSeqRef.current;
      submittingRef.current = true;
      setSubmitting(true);
      try {
        const result = await submitSellerReplyApi(id, { seller, yes, price });
        if (selectionSeqRef.current !== seq) return result.data;
        const shouldActivate =
          activeRequestIdRef.current == null || activeRequestIdRef.current === result.data.id;
        return recordSuccess(result, { setAsActive: shouldActivate });
      } catch (err) {
        if (selectionSeqRef.current === seq) recordError(err, "POST", `/sos/${id}/reply`);
        throw err;
      } finally {
        submittingRef.current = false;
        setSubmitting(false);
      }
    },
    [recordError, recordSuccess]
  );

  const acceptOffer = useCallback(
    async (id, sellerId) => {
      if (submittingRef.current) return null;
      const seq = selectionSeqRef.current;
      submittingRef.current = true;
      setSubmitting(true);
      try {
        const result = await acceptOfferApi(id, sellerId);
        if (selectionSeqRef.current !== seq) return result.data;
        const shouldActivate =
          activeRequestIdRef.current == null || activeRequestIdRef.current === result.data.id;
        return recordSuccess(result, { setAsActive: shouldActivate });
      } catch (err) {
        if (selectionSeqRef.current === seq) recordError(err, "POST", `/sos/${id}/accept/${sellerId}`);
        throw err;
      } finally {
        submittingRef.current = false;
        setSubmitting(false);
      }
    },
    [recordError, recordSuccess]
  );

  const loadRequestIntoConsole = useCallback(
    async (id) => {
      const seq = selectionSeqRef.current;
      setLoading(true);
      try {
        const result = await getSosStatusApi(id);
        const shouldActivate =
          activeRequestIdRef.current == null || activeRequestIdRef.current === result.data.id;
        if (selectionSeqRef.current !== seq) {
          return result.data;
        }
        return recordSuccess(result, { setAsActive: shouldActivate });
      } catch (err) {
        if (selectionSeqRef.current === seq) recordError(err, "GET", `/sos/${id}`);
        throw err;
      } finally {
        if (selectionSeqRef.current === seq) setLoading(false);
      }
    },
    [recordError, recordSuccess]
  );

  const clearError = useCallback(() => setError(""), []);
  const clearAlternativesError = useCallback(() => setAlternativesError(""), []);

  return {
    activeRequest,
    activeAlternatives,
    alternativesLoading,
    alternativesError,
    sessionRequests,
    loading,
    submitting,
    error,
    apiConnected,
    lastOperation,
    autoPolling,
    setAutoPolling,
    clearError,
    clearAlternativesError,
    createSos,
    refreshRequest,
    loadRequestIntoConsole,
    submitReply,
    acceptOffer,
    syncAlternatives,
  };
}
