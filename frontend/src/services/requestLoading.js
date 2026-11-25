let pendingRequests = 0;
const listeners = new Set();

export function subscribeToRequests(listener) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function hasPendingRequests() {
  return pendingRequests > 0;
}

export async function trackRequest(send) {
  if (++pendingRequests === 1) listeners.forEach((listener) => listener());
  try {
    return await send();
  } finally {
    if (--pendingRequests === 0) listeners.forEach((listener) => listener());
  }
}
