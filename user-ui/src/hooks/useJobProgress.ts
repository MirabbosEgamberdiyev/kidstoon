import { useEffect, useRef, useState } from 'react';
import { apiClient } from '../api/client';
import { JobStatus, JobStatusSseEvent, SseTicketResponse, StageType } from '../types/api';

const TERMINAL_STATUSES = new Set<JobStatus>(['COMPLETED', 'FAILED', 'CANCELLED', 'MODERATION_BLOCKED']);

export function computeProgressFromJob(status?: JobStatus, stage?: StageType | null): number {
  switch (status) {
    case 'COMPLETED':
      return 100;
    case 'DISTRIBUTING':
      return 96;
    case 'AWAITING_APPROVAL':
    case 'RENDERED':
      return 92;
    case 'CLIPS_READY':
      return 84;
    case 'IMAGES_READY':
      return 68;
    case 'CHARACTERS_READY':
    case 'MUSIC_READY':
      return 50;
    case 'SCRIPT_READY':
      return 30;
    case 'FAILED':
    case 'CANCELLED':
    case 'MODERATION_BLOCKED':
      return 0;
    default:
      switch (stage) {
        case 'DISTRIBUTION':
          return 95;
        case 'RENDER':
          return 88;
        case 'CLIPS':
          return 75;
        case 'IMAGES':
          return 58;
        case 'CHARACTERS':
        case 'MUSIC':
          return 40;
        default:
          return 12;
      }
  }
}

export function useJobProgressEvents(
  jobId: string | undefined,
  jobStatus: JobStatus | undefined,
  onEvent: (event: JobStatusSseEvent) => void,
  onPollRefresh: () => void
): { sseConnected: boolean } {
  const [sseConnected, setSseConnected] = useState(false);
  const onEventRef = useRef(onEvent);
  const onPollRef = useRef(onPollRefresh);
  onEventRef.current = onEvent;
  onPollRef.current = onPollRefresh;

  useEffect(() => {
    if (!jobId || !jobStatus || TERMINAL_STATUSES.has(jobStatus)) {
      setSseConnected(false);
      return;
    }

    let cancelled = false;
    let activeEs: EventSource | null = null;
    let retryTimer: ReturnType<typeof setTimeout> | null = null;
    let pollTimer: ReturnType<typeof setInterval> | null = null;
    let backoffMs = 1000;

    const startPolling = () => {
      if (pollTimer) return;
      pollTimer = setInterval(() => {
        if (!cancelled) {
          onPollRef.current();
        }
      }, 5000);
    };

    const stopPolling = () => {
      if (pollTimer) {
        clearInterval(pollTimer);
        pollTimer = null;
      }
    };

    const connect = async () => {
      if (cancelled || typeof EventSource === 'undefined') {
        startPolling();
        return;
      }

      try {
        const res = await apiClient<SseTicketResponse>(`/jobs/${jobId}/events/ticket`, {
          method: 'POST',
        });
        if (cancelled) return;

        const es = new EventSource(`/api/v1/jobs/${jobId}/events?ticket=${encodeURIComponent(res.ticket)}`);
        activeEs = es;
        backoffMs = 1000;
        setSseConnected(true);
        stopPolling();

        const handlePayload = (rawData: string) => {
          try {
            const parsed = JSON.parse(rawData) as JobStatusSseEvent;
            onEventRef.current(parsed);
          } catch {
            // Non-JSON heartbeat / connected payload
          }
        };

        es.addEventListener('job-status', (ev) => {
          handlePayload((ev as MessageEvent).data);
        });
        es.addEventListener('message', (ev) => {
          handlePayload((ev as MessageEvent).data);
        });

        es.onerror = () => {
          es.close();
          if (activeEs === es) {
            activeEs = null;
          }
          if (cancelled) return;
          setSseConnected(false);
          startPolling();
          const wait = backoffMs;
          backoffMs = Math.min(30000, backoffMs * 2);
          retryTimer = setTimeout(() => {
            void connect();
          }, wait);
        };
      } catch {
        if (cancelled) return;
        setSseConnected(false);
        startPolling();
        const wait = backoffMs;
        backoffMs = Math.min(30000, backoffMs * 2);
        retryTimer = setTimeout(() => {
          void connect();
        }, wait);
      }
    };

    void connect();

    return () => {
      cancelled = true;
      if (activeEs) {
        activeEs.close();
        activeEs = null;
      }
      if (retryTimer) {
        clearTimeout(retryTimer);
      }
      stopPolling();
      setSseConnected(false);
    };
  }, [jobId, jobStatus]);

  return { sseConnected };
}
