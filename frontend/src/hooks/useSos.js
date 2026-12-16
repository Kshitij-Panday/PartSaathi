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
  const [sessionRequests, setSessionRequests] = useState([]);
  const [loading, setLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");
  const [apiConnected, setApiConnected] = useState(null); // null = untested, true = confirmed, false = unreachable
  const [lastOperation, setLastOperation] = useState(null);
  const [autoPolling, setAutoPolling] = useState(true);

  const submittingRef = useRef(false);
  const pollingInFlightRef = useRef(false);

  const syncAlternatives = useCallback(async (sosId) => {
    if (!sosId) {
      setActiveAlternatives(null);
      return null;
    }
    try {
      const res = await getSosAlternativesApi(sosId);
      setActiveAlternatives(res.data);
      return res.data;
    } catch {
      return null;
    }
  }, []);

  const recordSuccess = useCallback((result, { setAsActive = true } = {}) => {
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
      setActiveRequest(sos);
      saveSessionRequestId(sos.id);
      syncAlternatives(sos.id);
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
    setLoading(true);
    getSosStatusApi(savedId)
      .then((result) => {
        if (!cancelled) {
          recordSuccess(result, { setAsActive: true });
        }
      })
      .catch((err) => {
        if (cancelled) return;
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
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [recordSuccess]);

  const refreshRequest = useCallback(
    async (id = activeRequest?.id, { silent = false } = {}) => {
      if (!id) return null;
      if (!silent) setLoading(true);
      try {
        const result = await getSosStatusApi(id);
        return recordSuccess(result, { setAsActive: true });
      } catch (err) {
        recordError(err, "GET", `/sos/${id}`);
        throw err;
      } finally {
        if (!silent) setLoading(false);
      }
    },
    [activeRequest?.id, recordError, recordSuccess]
  );

  // Poll GET /sos/{id} only while request is active (not accepted) and autoPolling is enabled.
  useEffect(() => {
    if (!activeRequest || activeRequest.accepted != null || !autoPolling) {
      return undefined;
    }

    const intervalId = setInterval(async () => {
      if (pollingInFlightRef.current || submittingRef.current) return;
      pollingInFlightRef.current = true;
      try {
        const result = await getSosStatusApi(activeRequest.id);
        recordSuccess(result, { setAsActive: true });
      } catch (err) {
        recordError(err, "GET", `/sos/${activeRequest.id}`);
      } finally {
        pollingInFlightRef.current = false;
      }
    }, POLL_INTERVAL_MS);

    return () => clearInterval(intervalId);
  }, [activeRequest, autoPolling, recordError, recordSuccess]);

  const createSos = useCallback(
    async ({ text, buyer } = {}) => {
      if (submittingRef.current) return null;
      submittingRef.current = true;
      setSubmitting(true);
      try {
        const result = await createSosApi({ text, buyer });
        return recordSuccess(result, { setAsActive: true });
      } catch (err) {
        recordError(err, "POST", "/sos");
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
      submittingRef.current = true;
      setSubmitting(true);
      try {
        const result = await submitSellerReplyApi(id, { seller, yes, price });
        const shouldActivate = activeRequest == null || activeRequest.id === result.data.id;
        return recordSuccess(result, { setAsActive: shouldActivate });
      } catch (err) {
        recordError(err, "POST", `/sos/${id}/reply`);
        throw err;
      } finally {
        submittingRef.current = false;
        setSubmitting(false);
      }
    },
    [activeRequest, recordError, recordSuccess]
  );

  const acceptOffer = useCallback(
    async (id, sellerId) => {
      if (submittingRef.current) return null;
      submittingRef.current = true;
      setSubmitting(true);
      try {
        const result = await acceptOfferApi(id, sellerId);
        const shouldActivate = activeRequest == null || activeRequest.id === result.data.id;
        return recordSuccess(result, { setAsActive: shouldActivate });
      } catch (err) {
        recordError(err, "POST", `/sos/${id}/accept/${sellerId}`);
        throw err;
      } finally {
        submittingRef.current = false;
        setSubmitting(false);
      }
    },
    [activeRequest, recordError, recordSuccess]
  );

  const loadRequestIntoConsole = useCallback(
    async (id) => {
      setLoading(true);
      try {
        const result = await getSosStatusApi(id);
        return recordSuccess(result, { setAsActive: activeRequest == null || activeRequest.id === result.data.id });
      } catch (err) {
        recordError(err, "GET", `/sos/${id}`);
        throw err;
      } finally {
        setLoading(false);
      }
    },
    [activeRequest?.id, recordError, recordSuccess]
  );

  const clearError = useCallback(() => setError(""), []);

  return {
    activeRequest,
    activeAlternatives,
    sessionRequests,
    loading,
    submitting,
    error,
    apiConnected,
    lastOperation,
    autoPolling,
    setAutoPolling,
    clearError,
    createSos,
    refreshRequest,
    loadRequestIntoConsole,
    submitReply,
    acceptOffer,
    syncAlternatives,
  };
}
